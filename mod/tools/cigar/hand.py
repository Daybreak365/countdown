"""손 모델 굽기: WebXR generic-hand (MIT, (c) 2019 Amazon) → 두 번 세분화한 스킨 메시.
blender --background --factory-startup --python hand.py
출력 hand.cgh: 'CGH1' int 정점수 삼각형색인수 뼈수(25), 뼈마다 {이름 24, 부모 i32, 바인드 행렬 f32x16(열 우선, 미터)},
 정점 36바이트 {f32x3 자리(m), i8x4 법선, f16x2 uv, u8x4 (ao, 손톱, 안쪽 주름, 0), u8x4 뼈, u8x4 무게}, u32 색인"""
import bpy, struct, json, sys, os, math
import numpy as np
from mathutils import Vector, Matrix
from mathutils.bvhtree import BVHTree
HERE='D:/countdown/mod/tools/cigar/'; OUT='D:/countdown/mod/src/main/resources/assets/newyearcountdown/cigar/hand.cgh'
raw=open(HERE+'src/hand_right.glb','rb').read(); jl=struct.unpack_from('<I',raw,12)[0]; g=json.loads(raw[20:20+jl]); b=raw[28+jl:]
def acc(i):
    a=g['accessors'][i]; v=g['bufferViews'][a['bufferView']]; n={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}[a['type']]; t={5126:'<f4',5121:'u1',5123:'<u2',5125:'<u4'}[a['componentType']]; s=np.dtype(t).itemsize*n; st=v.get('byteStride',s) or s; o=v.get('byteOffset',0)+a.get('byteOffset',0)
    return np.stack([np.frombuffer(b,t,n,o+k*st) for k in range(a['count'])]).astype(float)
pr=g['meshes'][0]['primitives'][0]; at=pr['attributes']; P,UV,J,W=acc(at['POSITION']),acc(at['TEXCOORD_0']),acc(at['JOINTS_0']).astype(int),acc(at['WEIGHTS_0']); F=acc(pr['indices']).astype(int).reshape(-1,3)
sk=g['skins'][0]; names=[g['nodes'][n]['name'] for n in sk['joints']]; ibm=acc(sk['inverseBindMatrices']); bind=[np.linalg.inv(m.reshape(4,4).T) for m in ibm]
par=[-1]*len(names)
for i,n in enumerate(sk['joints']):
    for k,m in enumerate(sk['joints']):
        if n in g['nodes'][m].get('children',[]): par[i]=k
print('JOINTS',[(n,par[i],np.round(bind[i][:3,3]*1000,1).tolist()) for i,n in enumerate(names)]); print('BOUNDS',P.min(0),P.max(0))
bpy.ops.object.select_all(action='SELECT'); bpy.ops.object.delete()
# 같은 자리의 정점은 하나로 (UV 이음새 때문에 갈라진 것)
key={}; idx=[]; uq=[]
for i,p in enumerate(P):
    k=tuple(np.round(p*1e5).astype(int)); 
    if k not in key: key[k]=len(uq); uq.append(i)
    idx.append(key[k])
me=bpy.data.meshes.new('hand'); tri=[[idx[a] for a in f] for f in F]; keep=[i for i,f in enumerate(tri) if len(set(f))==3]; me.from_pydata(P[uq].tolist(),[],[tri[i] for i in keep]); ul=me.uv_layers.new(name='UV')
for pi,i in enumerate(keep):
    for c in range(3): ul.data[pi*3+c].uv=UV[F[i][c]]
ob=bpy.data.objects.new('hand',me); bpy.context.collection.objects.link(ob); bpy.context.view_layer.objects.active=ob; ob.select_set(True)
for n in names: ob.vertex_groups.new(name=n)
for v,i in enumerate(uq):
    for c in range(4):
        if W[i][c]>0: ob.vertex_groups[J[i][c]].add([v],W[i][c],'ADD')
bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='SELECT'); bpy.ops.mesh.tris_convert_to_quads(face_threshold=math.radians(50),shape_threshold=math.radians(60)); bpy.ops.mesh.normals_make_consistent(inside=False); bpy.ops.object.mode_set(mode='OBJECT')
m=ob.modifiers.new('s','SUBSURF'); m.levels=2; m.render_levels=2; m.uv_smooth='PRESERVE_BOUNDARIES'
t=ob.modifiers.new('t','TRIANGULATE')
ev=ob.evaluated_get(bpy.context.evaluated_depsgraph_get()); d=ev.to_mesh(); V=np.array([v.co for v in d.vertices]); N=np.array([v.normal for v in d.vertices]); T=[tuple(p.vertices) for p in d.polygons]
print('SUBDIV',len(V),len(T))
# 뼈마디·힘줄·손끝: 매끈한 원본에 해부학적인 굴곡을 더한다 (뼈 좌표: +Y 손등, -Z 손끝)
def fr(i): m=bind[i]; o=m[:3,3]; return o,m[:3,0]/np.linalg.norm(m[:3,0]),m[:3,1]/np.linalg.norm(m[:3,1]),-m[:3,2]/np.linalg.norm(m[:3,2])
ix={n:i for i,n in enumerate(names)}; Wd=np.zeros((len(V),len(names)))
for v in d.vertices:
    for x in v.groups: Wd[v.index,x.group]=x.weight
D=np.zeros(len(V)); G=lambda x,s: np.exp(-(x/s)**2)
for fn in ['thumb','index-finger','middle-finger','ring-finger','pinky-finger']:
    seg=[i for n,i in ix.items() if n.startswith(fn)]; own=Wd[:,seg].sum(1); sc_=0.82 if fn[0]=='p' else 1.12 if fn=='thumb' else 1.0
    chain=[i for i in seg if 'tip' not in names[i]]
    for k,i in enumerate(chain):
        if k==0: continue
        o,lx,up,fw=fr(i); q=V-o; t,l,u=q@fw,q@lx,q@up; dors=np.clip(N@up,0,1); lat=np.abs(N@lx); mcp=(k==1 and fn!='thumb')
        if mcp: D+=own*0.0016*sc_*G(t+0.001,0.0085)*G(l,0.0075)*dors
        else: D+=own*sc_*(0.0008*G(t,0.0055)*dors+0.0007*G(t,0.006)*lat-0.0004*G(t-0.012,0.006)*(1-dors)*0.5)
        if k==len(chain)-1: D+=own*sc_*(0.0009*G(t-0.012,0.006)*np.clip(-(N@up),0,1)-0.0006*G(t-0.015,0.007)*dors)     # 손끝 살은 도톰, 손톱 자리는 납작
    if fn!='thumb':     # 손등 힘줄
        a,b=fr(ix[fn+'-metacarpal'])[0],fr(ix[fn+'-phalanx-proximal'])[0]; ab=b-a; tt=np.clip((V-a)@ab/(ab@ab),0,1); up=fr(ix[fn+'-metacarpal'])[2]; lx=np.cross(ab/np.linalg.norm(ab),up); dl=(V-a-tt[:,None]*ab)@lx
        D+=0.0009*G(dl,0.0026)*np.clip(N@up,0,1)*np.clip(tt*4,0,1)*np.clip((1-tt)*5,0,1)
V=V+N*D[:,None]
for v,co in zip(d.vertices,V): v.co=Vector(co)
d.update(); N=np.array([v.normal for v in d.vertices])
bvh=BVHTree.FromPolygons(V.tolist(),T); rng=np.random.default_rng(1); dirs=rng.normal(size=(96,3)); dirs/=np.linalg.norm(dirs,axis=1)[:,None]
ao=np.zeros(len(V))
for i in range(len(V)):
    n=Vector(N[i]); o=Vector(V[i])+n*0.0004; h=w=0
    for q in dirs:
        q=Vector(q); c=q.dot(n)
        if c<=0.05: continue
        w+=c; r=bvh.ray_cast(o,q,0.035)
        if r[0] is not None: h+=c*(1-r[3]/0.035)
    ao[i]=1-h/w
sw=[]
for v in d.vertices:
    gr=sorted(((x.weight,x.group) for x in v.groups),reverse=True)[:4]; s=sum(x[0] for x in gr) or 1; sw.append([(x[1],x[0]/s) for x in gr])
uvl=d.uv_layers[0].data; vm={}; out=[]; ind=[]
for p in d.polygons:
    for li in p.loop_indices:
        v=d.loops[li].vertex_index; uv=uvl[li].uv; k=(v,round(uv[0]*4096),round(uv[1]*4096))
        if k not in vm:
            vm[k]=len(out); jj=[x[0] for x in sw[v]]+[0]*(4-len(sw[v])); ww=[round(x[1]*255) for x in sw[v]]+[0]*(4-len(sw[v])); ww[0]+=255-sum(ww)
            nn=[int(round(max(-1,min(1,c))*127)) for c in N[v]]
            out.append(struct.pack('<3f4b2e4B4B4B',*V[v],*nn,0,uv[0],uv[1],int(ao[v]*255),0,0,0,*jj,*ww))
        ind.append(vm[k])
with open(OUT,'wb') as f:
    f.write(b'CGH1'+struct.pack('<3i',len(out),len(ind),len(names)))
    for i,n in enumerate(names): f.write(n.encode()[:24].ljust(24,b'\0')+struct.pack('<i',par[i])+struct.pack('<16f',*bind[i].T.reshape(-1)))
    f.write(b''.join(out)); f.write(np.array(ind,'<u4').tobytes())
print('WROTE',len(out),len(ind)//3,os.path.getsize(OUT))
# 미리보기
for p in me.polygons: p.use_smooth=True
sc=bpy.context.scene; sc.render.engine='CYCLES'; sc.cycles.samples=24; sc.render.resolution_x=900; sc.render.resolution_y=600; sc.world=bpy.data.worlds.new('w'); sc.world.use_nodes=True; sc.world.node_tree.nodes['Background'].inputs[1].default_value=0.35
L=bpy.data.lights.new('l','AREA'); L.energy=1.2; L.size=0.15; lo=bpy.data.objects.new('l',L); lo.location=(0.25,0.35,0.15); lo.rotation_euler=Vector((-0.25,-0.35,-0.15)).to_track_quat('-Z','Y').to_euler(); bpy.context.collection.objects.link(lo)
c=Vector(V.mean(0)); cam=bpy.data.cameras.new('c'); cam.lens=60; co=bpy.data.objects.new('c',cam); bpy.context.collection.objects.link(co); sc.camera=co
for k,v in {'top':(0,0.42,0.02),'side':(0.42,0.05,0),'palm':(0.05,-0.42,0.05)}.items():
    co.location=c+Vector(v); co.rotation_euler=(-Vector(v)).to_track_quat('-Z','Y').to_euler(); sc.render.filepath='C:/Users/User/.claude/jobs/146b6160/tmp/cigar/hand_'+k+'.png'; bpy.ops.render.render(write_still=True)
