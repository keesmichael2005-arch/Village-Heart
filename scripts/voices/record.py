# How the villagers' lines were recorded (docs/plans/villager-talk.md): python scripts/voices/record.py <character>, with pip qwen-tts, soundfile, faster-whisper and ffmpeg.
# Records every line of one character, trims and levels it, and checks the words with speech recognition (up to 4 takes, best one kept).
import json,sys,os,re,time,difflib,subprocess,numpy as np,torch,soundfile as sf
from qwen_tts import Qwen3TTSModel
from faster_whisper import WhisperModel
k=sys.argv[1]; d=json.load(open('scripts/voices/script.json')); os.makedirs('out',exist_ok=True); torch.set_num_threads(os.cpu_count())
m=Qwen3TTSModel.from_pretrained('Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign',device_map='cpu',dtype=torch.bfloat16); asr=WhisperModel('small.en',device='cpu',compute_type='int8')
norm=lambda s: re.sub(r"[^a-z ]","",s.lower().replace('-',' ')).split()
def trim(w,sr):
    h=sr//100; r=np.array([np.sqrt(np.mean(w[i:i+h]**2)) for i in range(0,len(w)-h,h)]); on=np.where(r>max(r.max()*.03,.002))[0]
    return w[max(0,on[0]-3)*h:min(len(w),(on[-1]+8)*h)]
rep=[]
for n,l in enumerate([l for l in d['lines'] if l['character']==k]):
    best=None; want=norm(l['text'])
    for take in range(4):
        torch.manual_seed(162+100*n+take); w,sr=m.generate_voice_design(text=l['text'],language='English',instruct=d['voices'][k],max_new_tokens=130)
        w=trim(np.asarray(w[0],dtype=np.float32),sr); sf.write('take.wav',w,sr)
        subprocess.run(['ffmpeg','-y','-loglevel','error','-i','take.wav','-ar','16000','-ac','1','take16.wav'],check=True)
        heard=' '.join(s.text for s in asr.transcribe(sf.read('take16.wav',dtype='float32')[0],language='en',beam_size=5)[0]).strip()
        score=difflib.SequenceMatcher(None,''.join(want),''.join(norm(heard))).ratio(); sec=len(w)/sr
        if sec>1.2+0.75*len(want): score-=.3   # rambling or a long silence
        if best is None or score>best[0]: best=(score,w,sr,heard,sec,take)
        if score>=.93: break
    s,w,sr,heard,sec,take=best
    sp=np.abs(w)>np.abs(w).max()*.05; w=w*min(.10/np.sqrt(np.mean(w[sp]**2)),.89/np.abs(w).max())
    sf.write(f"out/{l['id']}.wav",w,sr)
    subprocess.run(['ffmpeg','-y','-loglevel','error','-i',f"out/{l['id']}.wav",'-ac','1','-ar','44100','-c:a','libvorbis','-q:a','4',f"out/{l['id']}.ogg"],check=True); os.remove(f"out/{l['id']}.wav")
    h=sr//20; e=np.array([np.sqrt(np.mean(w[i:i+h]**2)) for i in range(0,len(w),h)]); e=np.clip(e/np.percentile(e,95),0,1)
    rep.append({**l,'seconds':round(sec,2),'loud':''.join('0123456789'[int(round(x*9))] for x in e),'score':round(s,2),'heard':heard,'take':take}); print(round(s,2),round(sec,1),l['id'],'|',l['text'],'|',heard,flush=True)
json.dump(rep,open(f'out/{k}.json','w'),indent=1)
