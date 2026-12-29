import json,sys,time,torch,soundfile as sf
from qwen_tts import Qwen3TTSModel
import os
d=json.load(open('probe/lines.json')); k=sys.argv[1]; c=d['characters'][k]; os.makedirs('out',exist_ok=True)
torch.set_num_threads(os.cpu_count()); torch.manual_seed(162)
def load(n): return Qwen3TTSModel.from_pretrained('Qwen/Qwen3-TTS-12Hz-1.7B-'+n,device_map='cpu',dtype=torch.bfloat16)
def done(name,w,sr,t): sf.write(f'out/{k}-{name}.wav',w,sr); print(k,name,round(len(w)/sr,1),'s audio in',round(time.time()-t),'s',flush=True)
t=time.time(); m=load('VoiceDesign'); print('loaded',round(time.time()-t),flush=True)
# auditions: the walk-past, the raid and the shoved line, each acted from the description
for i in (0,5,7):
    t=time.time(); w,sr=m.generate_voice_design(text=c['lines'][i],language='English',instruct=c['voice'],max_new_tokens=160)
    done(d['situations'][i],w[0],sr,t)
    if i==0: ref=(w[0],sr)
del m; import gc; gc.collect()
# the same voice carried to another line
b=load('Base'); t=time.time()
p=b.create_voice_clone_prompt(ref_audio=ref,ref_text=c['lines'][0])
w,sr=b.generate_voice_clone(text=c['lines'][3],language='English',voice_clone_prompt=p,max_new_tokens=160); done('hungry-samevoice',w[0],sr,t)
