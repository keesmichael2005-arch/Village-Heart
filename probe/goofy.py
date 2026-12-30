# One new character, one description per job: three lines, words checked, pitch measured, joined into one clip.
import sys,os,re,difflib,subprocess,json,numpy as np,torch,soundfile as sf
from qwen_tts import Qwen3TTSModel
from faster_whisper import WhisperModel
V={'a':"A big, lovable, dim-witted man with a very deep, thick, slow voice. Goofy and dopey, dragging his words, always a beat behind, cheerful and proud of silly ideas. Comic cartoon character, American accent.",
'b':"Very low-pitched, husky, slow bass male voice, mouth half open, sleepy and slack-jawed. A happy fool who is confused by everything and delighted by it. Exaggerated goofy cartoon acting.",
'c':"A deep, chesty, lumbering male voice, dopey and slow, with long drawn-out vowels and a dumb little chuckle. Simple-minded, friendly, over-confident. Exaggerated comic cartoon character."}
L=["Uhh... hi, boss. I forgot what I was doing. Was it you?","Is it raining? Or am I leaking?","I put a turnip on my head. Now I can't find the turnip."]
k=sys.argv[1]; os.makedirs('out',exist_ok=True); torch.set_num_threads(os.cpu_count())
m=Qwen3TTSModel.from_pretrained('Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign',device_map='cpu',dtype=torch.bfloat16); asr=WhisperModel('small.en',device='cpu',compute_type='int8')
norm=lambda s: re.sub(r"[^a-z ]","",s.lower()).split()
def pitch(w,sr):
    out=[]; n=int(sr*.05)
    for i in range(0,len(w)-2*n,n):
        x=w[i:i+2*n]-w[i:i+2*n].mean()
        if np.sqrt((x**2).mean())<.03: continue
        c=np.correlate(x,x,'full')[len(x)-1:]; lo,hi=sr//350,sr//50; j=lo+int(c[lo:hi].argmax())
        if c[j]>.4*c[0]: out.append(sr/j)
    return float(np.median(out)) if out else 0
clip=[]; rep=[]
for n,t in enumerate(L):
    best=None
    for take in range(3):
        torch.manual_seed(500+100*n+take); w,sr=m.generate_voice_design(text=t,language='English',instruct=V[k],max_new_tokens=160)
        w=np.asarray(w[0],dtype=np.float32); on=np.where(np.abs(w)>.02*np.abs(w).max())[0]; w=w[max(0,on[0]-sr//30):on[-1]+sr//12]
        sf.write('t.wav',w,sr); subprocess.run(['ffmpeg','-y','-loglevel','error','-i','t.wav','-ar','16000','-ac','1','t16.wav'],check=True)
        heard=' '.join(s.text for s in asr.transcribe(sf.read('t16.wav',dtype='float32')[0],language='en',beam_size=5)[0]).strip()
        s=difflib.SequenceMatcher(None,''.join(norm(t)),''.join(norm(heard))).ratio()
        if best is None or s>best[0]: best=(s,w,heard)
        if s>=.9: break
    s,w,heard=best; sp=np.abs(w)>np.abs(w).max()*.05; w=w*min(.10/np.sqrt(np.mean(w[sp]**2)),.89/np.abs(w).max())
    rep.append(dict(text=t,heard=heard,score=round(s,2),hz=round(pitch(w,sr)),seconds=round(len(w)/sr,1))); print(k,rep[-1],flush=True); clip+=[w,np.zeros(int(sr*.7),np.float32)]
sf.write(f'out/goofy-{k}.wav',np.concatenate(clip),sr); json.dump(rep,open(f'out/{k}.json','w'))
