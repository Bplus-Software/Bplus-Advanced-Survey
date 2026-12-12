from collections import Counter,defaultdict
import json,sys,osmium,gzip
# Approximate public urban Jeddah viewport; not a municipal boundary.
S,W,N,E=21.18,38.95,21.90,39.46
inside=lambda x,y:S<=y<=N and W<=x<=E
path='gcc.osm.pbf'; akeys=('name','name:ar','name:en','alt_name','alt_name:ar','alt_name:en','official_name','official_name:ar','official_name:en'); places={'suburb','quarter','neighbourhood'}
fp=osmium.FileProcessor(path).with_filter(osmium.filter.EntityFilter(osmium.osm.RELATION)); rels={}; wayids=set()
for o in fp:
 d=dict(o.tags)
 if not d.get('name') or d.get('boundary')!='administrative':continue
 if any('جدة'==d.get(z) or d.get(z,'').casefold() in {'jeddah','jiddah','jeddah governorate'} for z in akeys[:3]):print('City-shaped relation',o.id,d.get('admin_level'),d.get('name'),file=sys.stderr)
 if d.get('admin_level')!='10':continue
 mids=[m.ref for m in o.members if m.type=='w' and m.role=='outer']; rels[o.id]=(d,mids); wayids.update(mids)
print('Region boundary relations:',len(rels),file=sys.stderr)
localway={}; data=[]
def emit(kind,o,tags,x,y,extent=None):
 ns=list(dict.fromkeys(v.strip() for k in akeys if (v:=tags.get(k)) and v.strip()))
 if ns:
  d=[kind,o,ns,round(y,6),round(x,6)]
  if extent:d.append([round(v,6) for v in extent])
  data.append(d)
for o in osmium.FileProcessor(path).with_locations('flex_mem'):
 if isinstance(o,osmium.osm.Node):
  if o.tags.get('place') in places and o.location.valid() and inside(o.lon,o.lat):emit('d','n'+str(o.id),o.tags,o.lon,o.lat)
  continue
 if not isinstance(o,osmium.osm.Way): continue
 tags=o.tags; isroad= tags.get('highway') not in (None,'proposed','construction','planned','footway','path','steps','cycleway','track','service','pedestrian') and any(tags.get(k) for k in akeys[:3]); isplace=tags.get('place') in places
 if not (isroad or isplace or o.id in wayids):continue
 coords=[(n.lon,n.lat) for n in o.nodes if n.location.valid()]; valid=[(x,y) for x,y in coords if inside(x,y)]
 if not valid:continue
 if o.id in wayids:localway[o.id]=coords
 if isplace:emit('d','w'+str(o.id),tags,*valid[len(valid)//2]);continue
 if isroad:emit('s','w'+str(o.id),tags,*valid[len(valid)//2]);continue
for rid,(d,ids) in rels.items():
 if not ids or not all(i in localway for i in ids):continue
 xy=[pt for i in ids for pt in localway[i]]
 x0=min(x for x,y in xy);x1=max(x for x,y in xy); y0=min(y for x,y in xy);y1=max(y for x,y in xy)
 x,y=(x0+x1)/2,(y0+y1)/2
 if inside(x,y):emit('D','r'+str(rid),d,x,y,[y0,x0,y1,x1])
raw=json.dumps(data,ensure_ascii=False,separators=(',',':')).encode();open('jeddah-prototype.json.gz','wb').write(gzip.compress(raw,mtime=0));print('counts:',Counter(v[0] for v in data),'raw bytes',len(raw),'gzip bytes',len(gzip.compress(raw,mtime=0)),file=sys.stderr)
