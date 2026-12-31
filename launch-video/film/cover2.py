import cv2,json,numpy as np,film,comp,edit2; from PIL import Image,ImageDraw
P=cv2.imread('/tmp/w/cov.png'); I=json.load(open('/tmp/w/cov.json')); o=comp.put(P,edit2.moment('forgot',67.2,0),I,.8,glow=.06).astype(np.float32); H,W=o.shape[:2]
film.shade(o,470,330,.62); o=film.grade(o,1); im=Image.fromarray(o.clip(0,255).astype(np.uint8)[...,::-1]).convert('RGBA'); g=Image.new('RGBA',im.size,(0,0,0,0)); d=ImageDraw.Draw(g)
ic=Image.open(film.HERE+'/icon.png').resize((150,150),Image.LANCZOS); im.alpha_composite(ic,(W//2-75,215))
film.txt(d,(W/2,470),'إتقان',film.font('semibold',170),(255,250,238,255)); film.txt(d,(W/2,620),'راجع حفظك بين الدرس والتاني',film.font('semibold',62),(236,203,122,255)); film.txt(d,(W/2,710),'والكلمة الأخيرة دايمًا لشيخك',film.font('medium',50),(255,250,238,255))
from PIL import ImageFilter
a=g.getchannel('A').filter(ImageFilter.GaussianBlur(16)).point(lambda v:min(190,int(v*1.8))); s=Image.new('RGBA',im.size,(10,8,5,0)); s.putalpha(a); im=Image.alpha_composite(Image.alpha_composite(im,s),g); im.convert('RGB').save('/tmp/w/cover.png'); im.convert('RGB').resize((540,960),Image.LANCZOS).save('/tmp/w/cover_s.png')
