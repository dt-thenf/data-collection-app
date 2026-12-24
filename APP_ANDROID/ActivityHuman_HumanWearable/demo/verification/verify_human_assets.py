"""Validate every full-color RGBA animation against the live action mapping."""
from pathlib import Path
from PIL import Image
import json,re,hashlib
ROOT=Path(__file__).resolve().parents[1]
entries=json.loads((ROOT/'verification/human_actions/manifest.json').read_text())
mapping=(ROOT/'app/src/main/java/com/ssalab/logger/ui/ActivityPresentation.java').read_text()
names=set(re.findall(r'R\.drawable\.(ic_action_\w+)',mapping))
assets={Path(e['asset']).stem for e in entries}
assert names==assets and len(assets)==13,(names,assets)
for e in entries:
 p=ROOT/e['asset'];im=Image.open(p)
 assert im.mode=='RGBA' and im.size==(1024,512)
 assert hashlib.sha256(p.read_bytes()).hexdigest()==e['sha256']
 fingerprints=[]
 for i in range(8):
  f=im.crop(((i%4)*256,(i//4)*256,(i%4+1)*256,(i//4+1)*256))
  assert f.getchannel('A').getbbox() is not None
  assert f.getchannel('A').getextrema()[0]==0
  colors=f.getcolors(256*256);assert len(colors)>100,'Sprite must retain full-color shading'
  fingerprints.append(hashlib.sha256(f.tobytes()).hexdigest())
 assert len(set(fingerprints))>=4,'Motion requires distinct body poses'
 gif=Image.open(ROOT/'verification/human_actions'/f"{e['action']}.gif")
 assert gif.n_frames>=4 and gif.info.get('loop')==0
assert len(list((ROOT/'app/src/main/assets/action_people').glob('*.png')))==13
print('PASS: 13 RGBA sheets, 104 nonempty full-color frames, varying poses, label mapping and loop previews')
