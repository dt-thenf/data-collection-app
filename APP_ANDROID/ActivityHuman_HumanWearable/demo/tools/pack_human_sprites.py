"""Extract generated 4x2 animation cells and pack app-ready RGBA sheets.
Only frame slicing, common-scale fitting and placement are performed. Character
art is supplied by imagegen; this script does not paint or synthesize body poses.
"""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import json,hashlib,shutil,math
import numpy as np
from scipy import ndimage
ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'app/src/main/assets/action_people'
SOURCE=ROOT/'artwork/human_actions'
CHECK=ROOT/'verification/human_actions'
for p in [ASSETS,SOURCE,CHECK]:p.mkdir(parents=True,exist_ok=True)
entries=json.loads((ROOT/'tools/human_sprite_sources.json').read_text())
manifest=[];allframes={}
for e in entries:
 name=e['name'];src=Path(e.get('source',''));src=src if src.is_absolute() else ROOT/src
 if not src.is_file():continue
 target=SOURCE/f'{name}.png'
 if src.resolve()!=target.resolve():shutil.copy2(src,target)
 image=Image.open(target).convert('RGBA');w,h=image.size
 assert w>=4 and h>=2,(name,image.size)
 cw,ch=w//4,h//2
 # The generator may give the two rows unequal heights. Slice at the clear
 # separator between the rows instead of cutting a figure at image.height/2.
 alpha=np.array(image.getchannel('A'))>40
 score=alpha.sum(axis=1);lo,hi=h//3,2*h//3
 threshold=int(score[lo:hi].min())+max(4,int(w*.008))
 gaps=ndimage.find_objects(ndimage.label((score<=threshold)&(np.arange(h)>=lo)&(np.arange(h)<=hi))[0])
 ranges=[(g[0].start,g[0].stop) for g in gaps if g]
 gap=max(ranges,key=lambda g:g[1]-g[0]);split=(gap[0]+gap[1])//2
 row_edges=[0,split,h]
 cells=[image.crop((round((i%4)*w/4),row_edges[i//4],round((i%4+1)*w/4),row_edges[i//4+1])) for i in range(8)]
 bounds=[]
 for f in cells:
  # Select the cell's main sprite bounds, excluding detached fragments from
  # adjacent cells. Pixels inside the selected rectangle remain unchanged.
  labels,count=ndimage.label(np.array(f.getchannel('A'))>40)
  sizes=np.bincount(labels.ravel());sizes[0]=0
  main=int(sizes.argmax());ys,xs=np.nonzero(labels==main)
  bounds.append((int(xs.min()),int(ys.min()),int(xs.max()+1),int(ys.max()+1)))
 assert all(bounds),name
 assert any(f.getchannel('A').getextrema()[0]==0 for f in cells),'Transparency missing'
 # Preserve common scale for all poses in this action. Most actions are anchored
 # to the same ground line. Jump/fall preserve the source cell's vertical motion.
 if name == 'jumping':
  union=(min(b[0] for b in bounds),min(b[1] for b in bounds),max(b[2] for b in bounds),max(b[3] for b in bounds))
  views=[f.crop(union) for f in cells]
  scale=min(236/ (union[2]-union[0]),236/(union[3]-union[1]))
  frames=[]
  for f in views:
   f=f.resize((round(f.width*scale),round(f.height*scale)),Image.Resampling.LANCZOS)
   frame=Image.new('RGBA',(256,256));frame.alpha_composite(f,((256-f.width)//2,246-f.height));frames.append(frame)
 else:
  maxw=max(b[2]-b[0] for b in bounds);maxh=max(b[3]-b[1] for b in bounds)
  scale=min(236/maxw,236/maxh)
  base=188 if name in ['lying','crawl'] else 220 if name=='lowcrawl' else 246
  frames=[]
  for f,b in zip(cells,bounds):
   f=f.crop(b);f=f.resize((round(f.width*scale),round(f.height*scale)),Image.Resampling.LANCZOS)
   frame=Image.new('RGBA',(256,256));frame.alpha_composite(f,((256-f.width)//2,base-f.height));frames.append(frame)
 sheet=Image.new('RGBA',(1024,512))
 for i,f in enumerate(frames):sheet.alpha_composite(f,((i%4)*256,(i//4)*256))
 dest=ASSETS/f'ic_action_{name}.png';sheet.save(dest,optimize=True)
 allframes[name]=frames
 # GIF previews are opaque only for convenient viewing; Android uses RGBA PNG.
 previews=[]
 for f in frames:
  bg=Image.new('RGB',(256,256),'#EFF5F9');bg.paste(f,mask=f.getchannel('A'));previews.append(bg)
 ms=85 if name=='running' else 110 if name in ['walking','jumping'] else 180 if name in ['standing','lying','recognition'] else 140
 duration=[ms]*8
 if name=='falling':duration[-1]+=700
 previews[0].save(CHECK/f'{name}.gif',save_all=True,append_images=previews[1:],duration=duration,loop=0,disposal=2)
 manifest.append({'action':name,'asset':dest.relative_to(ROOT).as_posix(),'dimensions':[1024,512],'frames':8,'frame_ms':ms,'transparent':True,'source_sha256':hashlib.sha256(target.read_bytes()).hexdigest(),'sha256':hashlib.sha256(dest.read_bytes()).hexdigest()})
 # Keep source references portable in the delivered project.
 e['source']=target.relative_to(ROOT).as_posix()
(ROOT/'tools/human_sprite_sources.json').write_text(json.dumps(entries,ensure_ascii=False,indent=2)+'\n')
(CHECK/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
if allframes:
 font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',18)
 names=list(allframes);preview=Image.new('RGB',(4*220,math.ceil(len(names)/4)*255),'#EFF5F9');d=ImageDraw.Draw(preview)
 for i,name in enumerate(names):
  f=allframes[name][2].resize((210,210));x=(i%4)*220+5;y=(i//4)*255+5
  preview.paste(f,(x,y),f);d.text((x+100,y+215),name,font=font,fill='#203747',anchor='mt')
 preview.save(CHECK/'contact_sheet.png')
print('Packed',len(manifest),'animations')
