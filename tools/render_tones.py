"""Render original, periodic mono loops with numpy and soundfile."""
from pathlib import Path
import numpy as np
import soundfile as sf

RATE = 32000
rng = np.random.default_rng(27)
voices = {
    'felt': (.008,.76,[(1,1),(1.002,.34),(2,.39),(3.004,.15),(4.01,.11),(5.04,.032)]),
    'wood': (.004,.31,[(1,1),(2,.12),(2.97,.21),(5.15,.17)]),
    'string': (.006,.47,[(1,1),(2,.49),(3,.18),(4,.22),(5,.07),(7,.047)]),
    'air': (.22,1.08,[(1,.9),(.996,.42),(2.005,.24),(3,.06)]),
    'glass': (.012,.84,[(1,1),(2,.18),(2.756,.22),(4.11,.10)]),
    'pulse': (.008,.17,[(1,1),(2,.32),(3,.16),(4,.12),(6,.04)]),
}


def begin(bpm, beats=16):
    global mix, beat
    beat = 60 / bpm
    mix = np.zeros(round(RATE * beat * beats))


def layer(at, wave):
    start = round(at * beat * RATE) % len(mix)
    n = min(len(mix) - start, len(wave))
    mix[start:start+n] += wave[:n]
    mix[:len(wave)-n] += wave[n:]


def note(at, key, level, kind):
    attack, decay, harmonics = voices[kind]
    t = np.arange(round(7 * decay * RATE)) / RATE
    phase = 2 * np.pi * 440 * 2 ** ((key - 69) / 12) * t
    y = sum(a * np.sin(phase*h) * np.exp(-t * max(1,h**.72)/decay) for h,a in harmonics)
    layer(at, level * y * (1-np.exp(-t/attack)))


def drum(at, level, kick=False):
    t = np.arange(int(RATE*.34))/RATE
    if kick:
        wave = np.sin(2*np.pi*(95*t-3*np.exp(-t*38))) * np.exp(-t*17)
    else:
        wave = np.diff(rng.normal(size=len(t)+1)) * np.exp(-t*39)
    layer(at, wave * level * (1-np.exp(-t*1100)))


def export(name, space):
    dry = mix.copy()
    for delay, weight in [(.031,.1),(.057,.09),(.087,.065),(.13,.055),(.203,.05),(beat*.75,.12),(beat*1.5,.055)]:
        mix[:] += np.roll(dry, round(delay*RATE)) * weight * space
    mix[:] = np.tanh(mix / np.std(mix) * .22)
    mix[:] *= min(.86/np.max(np.abs(mix)), .18/np.std(mix))
    file = Path(__file__).resolve().parents[1] / 'app' / 'src' / 'main' / 'res' / 'raw' / ('tone_'+name+'.ogg')
    sf.write(file, mix, RATE, subtype='VORBIS')
    wave, rate = sf.read(file)
    print(name, 'seconds', len(wave)/RATE, 'rms', round(np.std(wave),3), 'peak', round(np.max(abs(wave)),3))
    assert rate==RATE and len(wave)==len(mix) and .1<np.std(wave)<.22 and np.max(np.abs(wave))<.99
    assert abs(wave[-1]-wave[0]) < .08


begin(76)
for bar,(low,mid,top) in enumerate([(50,57,66),(47,54,62),(43,50,59),(45,52,64)]):
    for i,key in enumerate([low,mid,top,mid]):
        note(4*bar+i+.017,key,[.34,.18,.22,.15][i],'felt')
for at,key in [(0,74),(1.5,76),(2,78),(3,81),(4,78),(5.5,76),(6,74),(8,71),(9.5,74),(10,78),(11.5,76),(12,73),(13.5,69),(15,76)]:
    note(at,key,.56 if at%2==0 else .4,'felt')
export('dawn',1)

begin(106)
for bar,low in enumerate([53,48,50,46]):
    note(4*bar,low,.52,'wood')
    note(4*bar+2.5,low+7,.34,'wood')
    for i,key in enumerate([[72,77,81,84,81],[79,76,72,79,76],[77,81,84,86,81],[82,77,74,72,77]][bar]):
        note(4*bar+[0,.55,1.5,2,3][i],key,[.74,.44,.48,.7,.5][i],'wood')
    drum(4*bar+1,.044)
    drum(4*bar+3,.038)
export('grove',.82)

begin(92)
for bar,chord in enumerate([(48,55,64,71),(45,52,60,67),(41,48,57,64),(43,50,59,65)]):
    for off,level in [(0,.34),(1.5,.22),(2.52,.28),(3.55,.15)]:
        for j,key in enumerate(chord):
            note(bar*4+off+j*.034,key,level,'string')
    for i in range(8):
        drum(4*bar+i*.5,.019 if i%2 else .033)
    for i,key in enumerate([[76,79,83],[81,76,72],[77,81,84],[83,79,74]][bar]):
        note(4*bar+[.5,1,2.5][i],key,.47,'string')
export('coast',.54)

begin(72,18)
for bar,keys in enumerate([(53,60,69),(48,55,64),(50,57,65),(46,53,62),(43,50,58),(48,55,65)]):
    for j,key in enumerate(keys):
        note(bar*3+j*.08,key,.23,'air')
    note(bar*3,[81,79,77,74,70,72][bar],.49,'glass')
    note(bar*3+1.66,[84,76,81,77,74,79][bar],.28,'glass')
export('stars',1.65)

begin(126)
for bar,keys in enumerate([[76,76,83,80],[78,78,85,83],[80,80,88,85],[83,81,80,78]]):
    for i in range(4):
        drum(bar*4+i,.49,True)
        drum(bar*4+i+.5,.052)
        note(bar*4+i+.5,[52,54,49,47][bar],.43,'pulse')
    for i,key in enumerate(keys):
        note(bar*4+[0,.5,1,2.5][i],key,.64,'pulse')
export('drive',.5)
