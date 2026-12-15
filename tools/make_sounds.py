"""Render the original mono interaction sounds. Uses only Python's stdlib."""
from array import array
from math import exp, sin, tau, pi, tanh, sqrt, log10
from pathlib import Path
from random import Random
import wave

RATE = 44100
DEST = Path(__file__).resolve().parents[1] / 'app/src/main/res/raw'
rng = Random(1703)


def write(name, track, peak):
    gain = peak / max(map(abs, track))
    pcm = array('h', (round(x * gain * 32767) for x in track))
    with wave.open(str(DEST / (name + '.wav')), 'wb') as f:
        f.setparams((1, 2, RATE, 0, 'NONE', 'NONE'))
        f.writeframes(pcm.tobytes())
    rms = sqrt(sum(x*x for x in track) / len(track))
    print(name, 'peak', round(20 * log10(peak), 1), 'dBFS, RMS', round(20 * log10(rms * gain), 1), 'dBFS')


def click(track, when, amp, length, pitch):
    start = int(when * RATE)
    for i in range(min(len(track) - start, int(7 * length * RATE))):
        t = i / RATE
        env = amp * exp(-t/length) * (1-exp(-t * 18000))
        tone = sum(sin(tau * pitch * f * t) * g for f, g in [(1, .65), (1.57, .27), (3.03, .12)])
        track[i + start] += env * (tone + .72 * rng.uniform(-1, 1))


# The wheel rolls over six teeth, then a little metal snap and band-limited air.
fire = [0.] * int(.78 * RATE)
for j, delay in enumerate([0, .012, .022, .030, .036, .041]):
    click(fire, delay, .25 + .045*j, .003, 1740 - j*85)
click(fire, .046, .92, .008, 815)
click(fire, .052, .43, .011, 2080)
lo = mid = hi = 0
for i in range(len(fire)):
    t = i/RATE - .048
    if t < 0: continue
    noise = rng.uniform(-1, 1)
    lo += .035*(noise-lo)
    mid += (.16 + .075*exp(-t*9))*(noise-mid)
    hi += .6*(noise-hi)
    env = (1-exp(-t*39))*exp(-t*7.5) * min(1, (.73-t)*30)
    fire[i] += env * (1.55*(mid-lo) + .18*(hi-mid) + .12*sin(tau*(210-280*t)*t)*exp(-t*12))
for j in range(14):
    t = rng.uniform(.09, .52)
    click(fire, t, .14*exp(-t*3), .0016, rng.uniform(1600, 3200))
write('ignite', [tanh(v*1.7) for v in fire], .66)

back = [0.] * int(.19*RATE)
click(back, 0, .58, .007, 1120)
click(back, .043, .84, .011, 690)
write('undo', back, .38)

# Short fibre rub, the lid meeting the carton, then a damped hollow knock.
lid = [0.] * int(.26*RATE)
lo = mid = 0.
for i in range(int(.055*RATE)):
    t = i/RATE
    noise = rng.uniform(-1, 1)
    lo += .045*(noise-lo)
    mid += .37*(noise-mid)
    lid[i] = .32*(mid-lo)*sin(pi*t/.055)**2
click(lid, .038, .36, .004, 1100)
click(lid, .043, .75, .011, 393)
click(lid, .047, .53, .014, 206)
click(lid, .072, .1, .007, 526)
write('lid', lid, .36)

# A short cardboard hinge and the soft scrape of paper on foil.
slide = [0.] * int(.66*RATE)
click(slide, .02, .31, .008, 538)
click(slide, .054, .1, .007, 1139)
lo = mid = high = 0.
for i in range(len(slide)):
    t = i / RATE
    friction = rng.uniform(-1, 1)
    lo += .058*(friction-lo)
    mid += .19*(friction-mid)
    high += .55*(friction-high)
    u = max(0., min(1., (t-.105)/.49))
    pressure = sin(u*pi)**1.7 * (.72 + .14*sin(41*t) + .08*sin(107*t))
    slide[i] += pressure*(.89*(mid-lo) + .20*(high-mid))
write('slide', slide, .19)
