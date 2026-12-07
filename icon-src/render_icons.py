# Renders icon_*.svg into res PNGs. Needs google-chrome (headless) and Pillow. Run from icon-src/.
import subprocess,os,sys
from PIL import Image
here=os.path.dirname(os.path.abspath(__file__));res=os.path.join(here,'..','app','src','main','res')
def shot(svg,out):
    html=os.path.join('/tmp','r.html');open(html,'w').write('<html><body style="margin:0;background:transparent">'+open(os.path.join(here,svg)).read()+'</body></html>')
    subprocess.run(['google-chrome','--headless','--no-sandbox','--disable-gpu','--hide-scrollbars','--default-background-color=00000000','--window-size=1024,1024','--screenshot='+out,html],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    return Image.open(out).convert('RGBA').crop((0,0,1024,1024))
fg=shot('icon_foreground.svg','/tmp/fg.png');sq=shot('icon_full_squircle.svg','/tmp/sq.png');ci=shot('icon_full_circle.svg','/tmp/ci.png')
for d,fs,ls in (('mdpi',108,48),('hdpi',162,72),('xhdpi',216,96),('xxhdpi',324,144),('xxxhdpi',432,192)):
    fg.resize((fs,fs),Image.LANCZOS).save(f'{res}/drawable-{d}/ic_launcher_foreground.png')
    sq.resize((ls,ls),Image.LANCZOS).save(f'{res}/mipmap-{d}/ic_launcher.png')
    ci.resize((ls,ls),Image.LANCZOS).save(f'{res}/mipmap-{d}/ic_launcher_round.png')
print('ok')
