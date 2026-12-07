from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.boundsPen import BoundsPen
f=TTFont('/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf');gs=f.getGlyphSet();cm=f.getBestCmap()
g=gs[cm[ord('N')]];p=SVGPathPen(gs);g.draw(p);b=BoundsPen(gs);g.draw(b);Np=p.getCommands();Nb=b.bounds
bw=26.2;gap=6;mw=38;total=bw+gap+mw;x0=50-total/2;mx=x0+bw+gap+mw/2;cy=50
def Bd():
    t=5.8;h=38;k=t/2;sy=29;mid=h/2;e=h-k
    path=(f"M{k},{k} H13 a{(mid-k)/2:.2f},{(mid-k)/2:.2f} 0 0 1 0,{mid-k:.2f} H{k} M{k},{mid} H14.5 a{(e-mid)/2:.2f},{(e-mid)/2:.2f} 0 0 1 0,{e-mid:.2f} H{k}")
    s=f'<g transform="translate({x0:.2f},{sy})" fill="none" stroke="#fff" stroke-width="{t}"><path d="M{k},0 V{h}"/><path d="{path}"/></g>'
    tk=''
    for i in range(7):
        hh=5.5 if i%2==0 else 3.4
        tk+=f'M{x0+1.1+i*4.0:.2f},{sy+h+2.8} v{hh} '
    return s+f'<path d="{tk}" stroke="#fff" stroke-width="2.3" fill="none"/>'
R=18
def arrows(head='solid',shaft='single',ticks=False,node=False,ring=False,north=False):
    cx=mx;h=''
    for rot in (0,90,180,270):
        big = north and rot==0
        L=R+(3 if big else 0)
        hl=10 if big else 9; hw=7.5 if big else 6.5
        if head=='solid': hp=f"0,{-L} {hw},{-L+hl} {-hw},{-L+hl}"
        else: hp=f"0,{-L} {hw},{-L+hl} 0,{-L+hl-3.5} {-hw},{-L+hl}"
        g=f'<polygon points="{hp}" fill="#fff"/>'
        base=L-hl+2
        if shaft=='single': g+=f'<line x1="0" y1="{-base}" x2="0" y2="-3" stroke="#fff" stroke-width="3.2"/>'
        else: g+=f'<line x1="-2.4" y1="{-base}" x2="-2.4" y2="-3" stroke="#fff" stroke-width="1.6"/><line x1="2.4" y1="{-base}" x2="2.4" y2="-3" stroke="#fff" stroke-width="1.6"/>'
        if ticks: g+=f'<line x1="-4.2" y1="-7.5" x2="4.2" y2="-7.5" stroke="#fff" stroke-width="1.7"/>'
        h+=f'<g transform="translate({cx},{cy}) rotate({rot})">{g}</g>'
    if node: h+=f'<circle cx="{cx}" cy="{cy}" r="4" fill="#fff"/><circle cx="{cx}" cy="{cy}" r="1.7" fill="#4C88C8"/>'
    else: h+=f'<rect x="{cx-2.4}" y="{cy-2.4}" width="4.8" height="4.8" fill="#fff"/>'
    if ring: h+=f'<circle cx="{cx}" cy="{cy}" r="{R+0.5}" fill="none" stroke="#fff" stroke-width="1.8" stroke-dasharray="none" opacity="1"/>'
    if north:
        s=6.2/(Nb[3]-Nb[1]); 
        h+=f'<g transform="translate({cx+R*0+11:.2f},{cy-R-1+6.2:.2f}) scale({s:.5f},{-s:.5f}) translate({-Nb[0]},0)" fill="#fff"><path d="{Np}"/></g>'
    return h
V={'A':dict(head='notch'),'B':dict(shaft='double'),'C':dict(north=True,head='notch'),'D':dict(ticks=True,node=True),'E':dict(ring=True,node=True,head='notch'),'F':dict(head='notch',ticks=True,node=True,north=True,ring=False)}
names={'A':'Notched arrowheads','B':'Double-line shafts','C':'Notched + small N on north arm','D':'Shaft ticks + centre node','E':'Outer ring + notched + node','F':'Notched + ticks + node + N'}
def icon(k,size,shape):
    rx=50 if shape=='c' else 22
    sc=0.88 if (V[k].get('ring')) else 1
    return f'<svg width="{size}" height="{size}" viewBox="0 0 100 100"><rect width="100" height="100" rx="{rx}" fill="#4C88C8"/>{Bd()}{arrows(**V[k])}</svg>'
cards=''
for k in 'ABCDEF':
    row=lambda bg:'<div class="r" style="background:%s">'%bg+''.join(icon(k,z,sh) for sh in 'cs' for z in (48,36,24))+'</div>'
    cards+=f'<div class="c"><div class="t"><b>{k}</b> {names[k]}</div><div class="big">{icon(k,150,"c")}{icon(k,150,"s")}</div>{row("#eef0f4")}{row("#11151b")}</div>'
html=f'<html><body style="margin:0;background:#e9ecf2;font-family:sans-serif"><div style="padding:14px 16px;font-weight:600">Variants of F, richer arrows (drawings, not device screenshots). Circle and squircle, then 48/36/24 px, light and dark.</div><div style="display:grid;grid-template-columns:repeat(3,384px);gap:14px;padding:0 16px">{cards}</div><style>.c{{background:#fff;border-radius:12px;padding:12px}}.t{{font-size:15px;margin-bottom:8px}}.big{{display:flex;gap:14px;margin-bottom:10px}}.r{{display:flex;gap:10px;padding:8px;border-radius:8px;margin-bottom:8px;align-items:center}}</style></body></html>'
open('icons7.html','w').write(html)
