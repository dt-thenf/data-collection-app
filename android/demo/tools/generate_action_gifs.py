"""Generate articulated, vector-defined activity icons and looping GIF assets.

No translation of static source images. Every frame is drawn from joint positions.
Run with Python 3 + Pillow. Preview SVG/GIF files are in verification/.
"""
from pathlib import Path
import math
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'app/src/main/assets/action_gifs'
CHECK = ROOT / 'verification'
OUT.mkdir(parents=True, exist_ok=True)
CHECK.mkdir(parents=True, exist_ok=True)
SIZE, SCALE, N = 240, 3, 32
TAU = 2 * math.pi

class VectorFrame:
    def __init__(self):
        self.image = Image.new('RGBA', (SIZE*SCALE, SIZE*SCALE))
        self.d = ImageDraw.Draw(self.image)
        self.svg = []
    def circle(self, p, radius, color=255):
        x,y=p; r=radius
        self.d.ellipse(((x-r)*SCALE,(y-r)*SCALE,(x+r)*SCALE,(y+r)*SCALE), fill=(color,color,color,255))
        self.svg.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{r}" fill="rgb({color},{color},{color})"/>')
    def line(self, points, width=13, color=255):
        self.d.line([(x*SCALE,y*SCALE) for x,y in points],fill=(color,color,color,255),width=round(width*SCALE),joint='curve')
        for point in points:self.circle(point,width/2,color)
        coords=' '.join(f'{x:.2f},{y:.2f}' for x,y in points)
        self.svg.append(f'<polyline points="{coords}" fill="none" stroke="rgb({color},{color},{color})" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>')
    def finish(self):
        return self.image.resize((SIZE,SIZE),Image.Resampling.LANCZOS)
    def xml(self):
        return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240">'+''.join(self.svg)+'</svg>'

def ik(a,b,upper,lower,bend=1):
    """Two-bone inverse kinematics: keep limb lengths fixed between endpoints."""
    dx,dy=b[0]-a[0],b[1]-a[1];dist=max(.001,math.hypot(dx,dy))
    dist=min(dist,upper+lower-.001)
    along=(upper*upper-lower*lower+dist*dist)/(2*dist)
    height=math.sqrt(max(0,upper*upper-along*along))
    actual=max(.001,math.hypot(dx,dy));ux,uy=dx/actual,dy/actual
    return (a[0]+ux*along+bend*uy*height,a[1]+uy*along-bend*ux*height)

def limb(v,a,joint,b,width=13,color=255):v.line([a,joint,b],width * 1.4,color)
def body(v,head,shoulder,hip,width=36):
    v.line([shoulder,hip],width)
    # Match the fuller original silhouette while keeping the head separate.
    dx,dy=head[0]-shoulder[0],head[1]-shoulder[1]
    dist=math.hypot(dx,dy)
    if dist < 39: head=(shoulder[0]+dx/dist*39,shoulder[1]+dy/dist*39)
    v.circle(head,17)

def foot(v,ankle,direction=1):v.line([ankle,(ankle[0]+direction*5,ankle[1])],16)
def gait_foot(t,x=116,base=205,stride=30,lift=19):
    return x+stride*math.cos(t),base-lift*max(0,-math.sin(t))

def walk(v,t,bent=False):
    bob=2*math.cos(2*t)
    hip=(109 if bent else 114,140+bob if bent else 130+bob)
    shoulder=(142,109+bob) if bent else (117,78+bob)
    head=(160,85+bob) if bent else (119,47+bob)
    for phase,col in ((t+math.pi,185),(t,255)):
        ankle=gait_foot(phase,109 if bent else 114,205,27 if bent else 30,13 if bent else 19)
        limb(v,hip,ik(hip,ankle,39,40),ankle,14,col);foot(v,ankle)
    body(v,head,shoulder,hip)
    for phase,col in ((t+math.pi,185),(t,255)):
        hand=(shoulder[0]-31*math.cos(phase),shoulder[1]+52) if not bent else (144-19*math.cos(phase),164)
        limb(v,shoulder,ik(shoulder,hand,30,31,-1),hand,12,col)

def running(v,t):
    bob=-5*math.sin(2*t)
    hip=(108,130+bob);shoulder=(126,80+bob);head=(137,52+bob)
    for phase,col in ((t+math.pi,185),(t,255)):
        # Facing right: planted foot travels backward; recovery lifts the heel
        # and carries the foot forward. Separate stance/swing avoids reversal.
        u=(phase/TAU)%1
        keys=[(0,[(146,201)]),(.37,[(82,202)]),(.57,[(65,162)]),
              (.78,[(114,155)]),(.9,[(147,181)]),(1,[(146,201)])]
        ankle=pose_at(keys,u)[0]
        limb(v,hip,ik(hip,ankle,41,43),ankle,14,col);foot(v,ankle)
    body(v,head,shoulder,hip)
    for phase,col in ((t+math.pi,185),(t,255)):
        angle=-.8*math.cos(phase)-.12
        elbow=(shoulder[0]+31*math.sin(angle),shoulder[1]+31*math.cos(angle))
        hand=(elbow[0]+27*math.cos(angle),elbow[1]-27*math.sin(-angle))
        limb(v,shoulder,elbow,hand,12,col)

def standing(v,t):
    # Front -> right profile -> front -> left profile, rotating the whole pose.
    turn=math.sin(t)
    amount=abs(turn)
    side=1 if turn>=0 else -1
    breath=math.sin(2*t)*.8
    def pose(front,profile):
        return (front[0]+(120+side*(profile[0]-120)-front[0])*amount,
                front[1]+(profile[1]-front[1])*amount)
    hip=pose((120,136),(116,136))
    shoulder=pose((120,79),(127,79-breath))
    head=pose((120,47),(138,47-breath))
    # Far limbs first, then torso and near limbs: profile overlaps naturally.
    far_knee=pose((108,170),(109,172));far_ankle=pose((107,205),(105,205))
    limb(v,hip,far_knee,far_ankle,14,185);foot(v,far_ankle,-side)
    far_elbow=pose((87,94),(111,103));far_hand=pose((87,143),(108,144))
    limb(v,shoulder,far_elbow,far_hand,12,185)
    near_knee=pose((132,170),(135,170));near_ankle=pose((133,205),(145,205))
    limb(v,hip,near_knee,near_ankle,14);foot(v,near_ankle,side)
    body(v,head,shoulder,hip,36-10*amount)
    near_elbow=pose((153,94),(143,103));near_hand=pose((153,143),(143,145))
    limb(v,shoulder,near_elbow,near_hand,12)
    if amount>.10:
        reach=12*min(1,amount*1.5)
        v.line([(head[0]+side*13,head[1]-1),
                (head[0]+side*(13+reach),head[1]+3)],8)

def sitting(v,t):
    # Stand -> lower onto the chair -> sit -> rise -> stand; the loop closes.
    u=(t/TAU)%1
    if u < .12: amount=0
    elif u < .40: amount=(u-.12)/.28
    elif u < .64: amount=1
    elif u < .92: amount=1-(u-.64)/.28
    else: amount=0
    amount=amount*amount*(3-2*amount)
    def mix(a,b):return (a[0]+(b[0]-a[0])*amount,a[1]+(b[1]-a[1])*amount)
    # Draw the chair first so that the person remains in front of it.
    v.line([(81,85),(81,163),(168,163)],7,165)
    v.line([(86,163),(86,207)],7,165)
    v.line([(164,163),(164,207)],7,165)
    hip=mix((104,133),(120,153))
    shoulder=mix((106,79),(113,101))
    head=mix((106,47),(113,70))
    for start_knee,start_ankle,end_knee,end_ankle,col in (
            ((97,169),(96,205),(145,155),(147,205),185),
            ((113,169),(115,205),(158,157),(164,205),255)):
        knee=mix(start_knee,end_knee);ankle=mix(start_ankle,end_ankle)
        limb(v,hip,knee,ankle,14,col);foot(v,ankle)
    body(v,head,shoulder,hip)
    for elbow0,hand0,elbow1,hand1,col in (
            ((87,107),(86,145),(105,130),(142,140),185),
            ((128,107),(129,145),(134,131),(154,143),255)):
        limb(v,shoulder,mix(elbow0,elbow1),mix(hand0,hand1),12,col)

def lying(v,t):
    # Raise the upper body, bend an arm to adjust the head, then lie back down.
    u=(t/TAU)%1
    rise=(1-math.cos(TAU*u))*.5
    ease=rise*rise*(3-2*rise)
    def mix(a,b):return (a[0]+(b[0]-a[0])*ease,a[1]+(b[1]-a[1])*ease)
    head=mix((43,169),(51,149))
    shoulder=mix((71,181),(82,168))
    hip=(123,185)
    far_knee=mix((153,160),(152,155))
    limb(v,hip,far_knee,(195,189),14,185)
    limb(v,hip,(159,189),(207,189),14)
    limb(v,shoulder,mix((91,199),(75,151)),mix((123,199),(48,153)),11,185)
    body(v,head,shoulder,hip)
    limb(v,shoulder,mix((91,199),(105,196)),mix((123,199),(135,196)),11)

def lowcrawl(v,t):
    # Hands and knees: belly above ground, opposite hand/knee advance together.
    b=2*math.cos(2*t)
    hip=(91,132+b);shoulder=(150,122+b);head=(180,108+b)
    for phase,col in ((t+math.pi,185),(t,255)):
        knee=(94+19*math.cos(phase),185-9*max(0,-math.sin(phase)))
        ankle=(knee[0]-37,knee[1]+11)
        limb(v,hip,knee,ankle,14,col)
        hand=(160-22*math.cos(phase),201-12*max(0,math.sin(phase)))
        limb(v,shoulder,ik(shoulder,hand,39,40,-1),hand,12,col)
    body(v,head,shoulder,hip)

def crawl(v,t):
    # Prone crawl: torso stays close to ground; elbows pull and knees push.
    b=1.5*math.sin(2*t)
    hip=(89,180+b);shoulder=(147,173+b);head=(178,156+b)
    for phase,col in ((t+math.pi,185),(t,255)):
        knee=(60+12*math.cos(phase),173-15*(1-math.sin(phase))/2)
        ankle=(22+8*math.cos(phase),194-7*max(0,-math.sin(phase)))
        limb(v,hip,knee,ankle,13,col)
        elbow=(143+12*math.cos(phase),202)
        hand=(189+17*math.cos(phase),202-9*max(0,-math.sin(phase)))
        limb(v,shoulder,elbow,hand,12,col)
    body(v,head,shoulder,hip)

# Explicit poses make preparation, takeoff, landing and a fall legible.
# head, shoulder, hip, left elbow/hand, right elbow/hand, left knee/ankle, right knee/ankle.
JUMP=[
 (0,[(120,75),(120,105),(120,153),(97,131),(92,155),(143,131),(148,155),(92,174),(103,205),(148,174),(137,205)]),
 (.18,[(120,92),(120,122),(120,166),(91,132),(75,147),(149,132),(165,147),(91,184),(103,205),(149,184),(137,205)]),
 (.38,[(120,45),(120,75),(120,128),(95,62),(82,36),(145,62),(158,36),(110,164),(109,198),(130,164),(131,198)]),
 (.54,[(120,49),(120,79),(120,127),(98,57),(86,30),(142,57),(154,30),(102,152),(91,181),(138,152),(149,181)]),
 (.72,[(120,60),(120,90),(120,140),(94,98),(77,79),(146,98),(163,79),(108,170),(106,205),(132,170),(134,205)]),
 (.88,[(120,88),(120,118),(120,163),(94,134),(92,154),(146,134),(148,154),(92,182),(103,205),(148,182),(137,205)]),
 (1,[(120,75),(120,105),(120,153),(97,131),(92,155),(143,131),(148,155),(92,174),(103,205),(148,174),(137,205)])]
FALL=[
 (0,[(121,47),(121,78),(118,135),(98,107),(92,137),(145,103),(159,131),(101,171),(87,207),(136,172),(145,207)]),
 (.18,[(109,51),(118,82),(133,136),(85,87),(68,58),(148,67),(161,39),(155,161),(183,186),(130,177),(128,207)]),
 (.4,[(72,111),(94,126),(143,150),(68,137),(44,122),(111,99),(126,71),(180,147),(209,170),(158,180),(185,206)]),
 (.59,[(36,174),(65,187),(120,189),(78,208),(109,208),(84,165),(112,158),(157,188),(202,195),(152,158),(187,177)]),
 (1,[(36,174),(65,187),(120,189),(78,208),(109,208),(84,165),(112,158),(157,188),(202,195),(152,158),(187,177)])]

def pose_at(keys,u):
    for (a,pa),(b,pb) in zip(keys,keys[1:]):
        if a<=u<=b:
            v=(u-a)/(b-a);v=v*v*(3-2*v)
            return [(x+(xx-x)*v,y+(yy-y)*v) for (x,y),(xx,yy) in zip(pa,pb)]
    return keys[-1][1]

def articulated(v,points):
    h,s,p,e1,w1,e2,w2,k1,a1,k2,a2=points
    limb(v,p,k1,a1,14,185);foot(v,a1)
    limb(v,s,e1,w1,12,185)
    body(v,h,s,p)
    limb(v,p,k2,a2,14);foot(v,a2)
    limb(v,s,e2,w2,12)

def jumping(v,t):articulated(v,pose_at(JUMP,t/TAU))
def falling(v,t):articulated(v,pose_at(FALL,t/TAU))

def climbing(v,t):
    # A continuous downward rung flow represents upward progress.
    for x in (156,196):v.line([(x,21),(x,218)],6,155)
    shift=(t/TAU)*32
    for i in range(-1,7):
        y=28+i*32+shift
        if 22<y<217:v.line([(156,y),(196,y)],5,155)
    b=3*math.cos(2*t);hip=(112,139+b);shoulder=(120,87+b);head=(123,56+b)
    for phase,col in ((t+math.pi,185),(t,255)):
        ankle=(157,181+19*math.cos(phase))
        knee=ik(hip,ankle,37,39,1)
        limb(v,hip,knee,ankle,14,col)
        hand=(157,67-22*math.cos(phase))
        limb(v,shoulder,ik(shoulder,hand,30,32,-1),hand,12,col)
    body(v,head,shoulder,hip)

SPECS=[
 ('walking','Đi bộ',walk,'#006C87',40),
 ('standing','Đứng',standing,'#255EA0',80),
 ('lying','Nằm',lying,'#7443A2',80),
 ('sitting','Ngồi',sitting,'#7443A2',80),
 ('running','Chạy bộ',running,'#146B43',30),
 ('bent','Đi khom lưng',lambda v,t:walk(v,t,True),'#974600',50),
 ('lowcrawl','Bò thấp',lowcrawl,'#7B5E00',50),
 ('crawl','Bò trườn',crawl,'#006C87',60),
 ('falling','Ngã',falling,'#AC2B45',60),
 ('jumping','Nhảy',jumping,'#974600',50),
 ('climbing','Leo thang',climbing,'#255EA0',50)]

def indexed(im,white=True):
    # GIF has binary alpha. Reserve palette index zero for a clean transparent background.
    rgb=Image.new('RGB',im.size,(0,0,0));rgb.paste(im,mask=im.getchannel('A'))
    palette=rgb.quantize(colors=254)
    data=bytearray(palette.tobytes());alpha=im.getchannel('A').tobytes()
    for i,a in enumerate(alpha):data[i]=data[i]+1 if a>=110 else 0
    result=Image.frombytes('P',im.size,bytes(data))
    result.putpalette([0,0,0]+palette.getpalette()[:762]);result.info['transparency']=0
    return result

def colorize(im,color):
    ink=Image.new('RGBA',im.size,color);ink.putalpha(im.getchannel('A'));return ink

def main():
    all_frames=[]
    for name,title,fn,color,duration in SPECS:
        frames=[]
        for i in range(N):
            v=VectorFrame();fn(v,TAU*i/N);frames.append(v.finish())
            if i in (0,8,16,24):
                vector=CHECK/'action_vectors'/name;vector.mkdir(parents=True,exist_ok=True)
                (vector/f'pose_{i:02d}.svg').write_text(v.xml())
        gif=[indexed(frame) for frame in frames]
        gif[0].save(OUT/f'ic_action_{name}.gif',save_all=True,append_images=gif[1:],duration=duration,loop=0,transparency=0,disposal=2,optimize=False)
        all_frames.append([colorize(f,color) for f in frames])
    font='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
    label=ImageFont.truetype(font,19);small=ImageFont.truetype(font,13)
    previews=[]
    for i in range(N):
        sheet=Image.new('RGB',(1000,800),'#eaf0f5');d=ImageDraw.Draw(sheet)
        d.text((28,17),'11 ICON CHUYỂN ĐỘNG THEO HÀNH ĐỘNG',font=label,fill='#152b3c')
        for j,(_,title,_,color,_) in enumerate(SPECS):
            x=20+(j%4)*245;y=62+(j//4)*244
            d.rounded_rectangle((x,y,x+229,y+228),radius=19,fill='white')
            im=all_frames[j][i].resize((190,190),Image.Resampling.LANCZOS)
            sheet.paste(im,(x+19,y+2),im)
            d.text((x+114,y+197),title,font=label,fill=color,anchor='mm')
        d.text((25,778),'Đứng: xoay cả người. Ngồi: đứng lên/ngồi xuống. Nằm: nâng vai và tay.',font=small,fill='#526577')
        previews.append(sheet)
    previews[0].save(CHECK/'action-icons-preview.gif',save_all=True,append_images=previews[1:],duration=55,loop=0)
    # Contact sheet checks four distinct poses per action.
    contact=Image.new('RGB',(1040,11*214),'#eef2f6');d=ImageDraw.Draw(contact)
    for j,(_,title,_,color,_) in enumerate(SPECS):
        d.text((10,j*214+10),title,font=label,fill=color)
        for col,i in enumerate((0,8,16,24)):
            im=all_frames[j][i].resize((185,185),Image.Resampling.LANCZOS)
            contact.paste(im,(205+col*205,j*214+12),im)
    contact.save(CHECK/'action-poses.png')
    print('Generated 11 GIFs, 32 articulated frames each, preview and SVG reference poses.')

if __name__=='__main__':main()
