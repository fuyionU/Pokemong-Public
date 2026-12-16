"""Build the Starbrook arena express set in Blender and export its render geometry.
Blender metres (east, north, up), left unchanged from the Starbrook II study.
Run on a copy with Blender -b --factory-startup -P make_town.py. Set PP to
the development root and STAGE to a disposable output folder.
"""
import bpy, math, os, random, mathutils, json, sys
from mathutils import Vector, Matrix
from math import *
from pathlib import Path
from collections import defaultdict
from bpy_extras.object_utils import world_to_camera_view
work=Path(os.environ.get('STAGE', Path.cwd()/'data')).resolve()
work.mkdir(parents=True,exist_ok=True)
lights=[]; pickups=[]; petals=[]
P=Path(os.environ['PP'])/'assets'
A=P/'environments/Black:White_标志性建筑素材'
C=P/'characters/pokemon-bw-character-assets/overworld/human'
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
rnd=random.Random(63491)
R=rnd.uniform
pick=rnd.choice
def hexrgb(h):
    return tuple((int(h[i:i+2],16)/255)**2.2 for i in (0,2,4))
mats={}
def mat(h,emit=0,rough=.85,tex=False):
    if isinstance(h,bpy.types.Material):return h
    key=h,emit,rough,tex
    if key in mats:return mats[key]
    m=bpy.data.materials.new(h);mats[key]=m
    c=hexrgb(h)
    m.diffuse_color=(*c,1)
    m.use_nodes=True
    tree=m.node_tree
    b=tree.nodes.get('Principled BSDF')
    b.inputs['Base Color'].default_value=(*c,1)
    b.inputs['Roughness'].default_value=rough
    if emit:
        b.inputs['Emission Color'].default_value=(*c,1)
        b.inputs['Emission Strength'].default_value=emit

    if tex:
        def N(ty):return tree.nodes.new('ShaderNode'+ty)
        con=tree.links.new
        snap=N('VectorMath');snap.operation='SNAP';snap.inputs[1].default_value=(.055,.055,.055)
        con(N('TexCoord').outputs['Object'],snap.inputs[0])
        noise=N('TexNoise');noise.inputs['Scale'].default_value=4.8;noise.inputs['Detail'].default_value=3
        con(snap.outputs[0],noise.inputs[0])
        mul=N('ValToRGB');r=mul.color_ramp;r.interpolation='CONSTANT'
        r.elements.remove(r.elements[1]);r.elements[0].color=(*[i*.39 for i in c],1)
        for pos,k in [(.328,.6),(.438,.79),(.50,.94),(.579,1.16),(.66,1.43)]:
            r.elements.new(pos).color=(*[min(i*k,1) for i in c],1)
        con(noise.outputs[0],mul.inputs[0]);con(mul.outputs[0],b.inputs['Base Color'])
        bump=N('Bump');bump.inputs['Strength'].default_value=.18;bump.inputs['Distance'].default_value=.013
        con(mul.outputs[0],bump.inputs['Height']);con(bump.outputs[0],b.inputs['Normal'])
    return m
def palette(st,**kw):return [mat(h,**kw) for h in st.split()]
stone=palette('5E6374 686D83 76788A 83838D 555971 797685 737389',tex=True)
slab=palette('A89E90 B5A896 A89F9F 9595A1 8F8D8E C6B6A1',tex=True)
pave=palette('8F8280 A99A94 ACA39B 877F83 978F8B B3A59F A49A98',tex=True,rough=.49)
rocks=palette('343C50 434656 424558 626277 525773 424959 555464',tex=True)
metal='242733';bronze='AF7640';cap='464256';gold='E4AF5A';mortar='3F3D50';soil='423F47'
wood=palette('774D38 805845 99684B 92644A 785645',tex=True)
leaves=palette('325B54 23534D 366058 597757 23474B 39765F')
grass=palette('577957 68804A 698559 9BA259 628F67 697D4B 5B756B')
moss=palette('435D43 455D45 586347 546D46',tex=True)
pine=palette('1B3843 20444D 17434C 285454 2B5858 3C6962')
autumn=palette('AD4931 E17133 CE452B B83135 D35132 E07839 FC9956')
flowers=palette('FFA273 FFEBA6 EA795C C6BBFF BBC7FA A980FF')
glass=mat('FFAC3A',9);core=mat('FFE5A0',14);tiny=mat('FFD077',3);blueglow=mat('80E7FB',2)
batches=defaultdict(lambda: [[],[],[],{},[]]);part='ground'
def geo(v,f,m):
    ma=mat(m)
    V,F,IDX,D,M=batches[part]
    if ma not in D:D[ma]=len(M);M.append(ma)
    n=len(V);V.extend(v);F.extend([tuple(n+i for i in face) for face in f]);IDX.extend([D[ma]]*len(f))
def flush():
    for name,(v,f,idx,md,ms) in batches.items():
        mesh=bpy.data.meshes.new(name);mesh.from_pydata(v,[],f)
        for m in ms:mesh.materials.append(m)
        mesh.polygons.foreach_set('material_index',idx);mesh.update()
        ob=bpy.data.objects.new(name,mesh);s.collection.objects.link(ob)
    batches.clear()
faces=[(3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)]
def box(x,y,z,w,d,h,m,a=0,bevel=0):
    # bottom Z
    u=w/2;v=d/2
    c=cos(a);sn=sin(a)
    rect=[(-u,-v),(u,-v),(u,v),(-u,v)]
    if not bevel:
        geo([(x+i*c-j*sn,y+i*sn+j*c,k) for k in(z,z+h) for i,j in rect],faces,m)
    else:
        b=min(u*.65,v*.65,bevel)
        geo([(x+i*c-j*sn,y+i*sn+j*c,k) for k in (z,z+h-b) for i,j in rect]+[(x+i*(1-b/u)*c-j*(1-b/v)*sn,y+i*(1-b/u)*sn+j*(1-b/v)*c,z+h) for i,j in rect],[faces[0],(8,9,10,11)]+faces[2:]+[tuple(o+4 for o in fa) for fa in faces[2:]],m)
def beam(p,q,r,m,t=None,n=7):
    p,q=Vector(p),Vector(q)
    if t==None:t=r
    D=(q-p).normalized()
    a=D.orthogonal().normalized();b=D.cross(a)
    sides=[a*cos(i*tau/n)+b*sin(i*tau/n) for i in range(n)]
    geo([list(p+r*u) for u in sides]+[list(q+t*u) for u in sides],[(i,(i+1)%n,(i+1)%n+n,i+n) for i in range(n)]+[tuple(range(n-1,-1,-1)),tuple(range(n,n*2))],m)
def post(x,y,z,r,h,m,t=None,n=7):beam((x,y,z),(x,y,z+h),r,m,t,n)
def rock(x,y,z,w,d,h,m,n=6,emit=True):
    a=R(0,6.28)
    rim=[(w*R(.77,1.16)*cos(i*tau/n+a),d*R(.85,1.16)*sin(i*tau/n+a)) for i in range(n)]
    verts=[(x+i*k,y+j*k,z+h*(u+R(-.076,.076))) for k,u in ((.86,0),(1,.66),(.69,1)) for i,j in rim]
    if not emit:return
    geo(verts,[(i+k,(i+1)%n+k,(i+1)%n+n+k,i+n+k) for k in(0,n) for i in range(n)]+[tuple(range(n*2,n*3)),tuple(range(n-1,-1,-1))],m)
def light(x,y,z,power,radius=.45,color=(1,.415,.121)):
    lights.append([x,z,-y,power,radius,*color])
    l=bpy.data.lights.new('L',type='POINT');l.energy=power;l.color=color;l.shadow_soft_size=radius
    o=bpy.data.objects.new('L',l);s.collection.objects.link(o);o.location=(x,y,z)
    return o
def building(id,x,y,z,width,ang=0):
    path=next(A.glob(f'*/{id}*/model.glb'))
    bpy.ops.import_scene.gltf(filepath=str(path))
    obj=next(o for o in bpy.context.selected_objects if o.type=='MESH')
    obj.data.transform(obj.matrix_world);obj.parent=None;obj.matrix_world=Matrix.Identity(4)
    lo,hi=[Vector(fn(c) for c in zip(*[v.co[:] for v in obj.data.vertices])) for fn in (min,max)]
    scale=width/(hi.x-lo.x)
    obj.data.transform(Matrix.Scale(scale,4)@Matrix.Translation(Vector((-(hi.x+lo.x)*.5,-lo.y,-lo.z))))
    obj.location=(x,y,z);obj.rotation_euler.z=ang
    for m in obj.data.materials:
        t=m.node_tree
        b=t.nodes.get('Principled BSDF')
        b.inputs['Metallic'].default_value=0;b.inputs['Roughness'].default_value=.83
        for tex in t.nodes:
            if tex.type=='TEX_IMAGE':tex.interpolation='Closest'
        if 'h_mado' in m.name or 'light1' in m.name:
            b.inputs['Emission Color'].default_value=(1,.468,.134,1)
            b.inputs['Emission Strength'].default_value=.67 if 'h_mado' in m.name else .99
    obj.name='Landmark_'+str(id)
    return obj
def floor(x0,x1,y0,y1,z,pal=pave,sz=.46):
    box((x0+x1)/2,(y0+y1)/2,z-.19,x1-x0,y1-y0,.149,mortar)
    n=round((y1-y0)/sz);dd=(y1-y0)/n
    for j in range(n):
        l=x0
        while l<x1-.001:
            w=min(x1-l,dd*R(1.1,2.18))
            if x1-l-w<.23:w=x1-l
            box(l+w/2,y0+(j+.5)*dd,z-.053,w-.009,dd-.009,.053+R(-.006,.006),pick(pal),bevel=.012);l+=w
def wall(x1,y1,x2,y2,lower,z,coping=True):
    L=hypot(x2-x1,y2-y1);a=atan2(y2-y1,x2-x1)
    n=max(1,round((z-lower)/.35));dh=(z-lower)/n
    for j in range(n+int(coping)):
        l=0
        while l<L-.01:
            w=min(L-l,R(.53,1.05))
            if L-l-w<.25:w=L-l
            u=(l+w/2)/L
            box(x1+(x2-x1)*u,y1+(y2-y1)*u,lower+j*dh,w-.006,R(.36,.45) if j<n else .55,dh-.004 if j<n else .17,pick(stone if j<n else slab),a,.026)
            l+=w
def rail(x1,y1,x2,y2,z,kind='iron',h=.84):
    n=ceil(hypot(x1-x2,y1-y2)/1.75)
    for i in range(n+1):
        x=x1+(x2-x1)*i/n;y=y1+(y2-y1)*i/n
        box(x,y,z,.21,.21,h+.08,metal if kind=='iron' else wood[0],bevel=.03)
        box(x,y,z+h,.27,.27,.12,bronze if kind=='iron' else wood[2],bevel=.03)
    for t in [.1,h*.89]:
        beam((x1,y1,z+t),(x2,y2,z+t),.068,metal if kind=='iron' else wood[2],n=5)
    if kind=='iron':
        for i in range(1,n*5):
            post(x1+(x2-x1)*i/(n*5),y1+(y2-y1)*i/(n*5),z+.1,.027,h*.8,metal,n=4)
def lamp(x,y,z,k=1,p=190):
    for dz,r,b,mt in [(0,.26,.15,cap),(.15,.174,.28,metal),(.42,.084,1.48,metal),(1.72,.136,.095,bronze),(1.87,.25,.07,bronze),(1.94,.215,.42,glass),(2.36,.31,.074,metal),(2.43,.18,.1,bronze)]:
        post(x,y,z+dz*k,r*k,b*k,mt,n=8)
    for i in range(4):
        a=i*pi/2+.785
        post(x+.22*k*cos(a),y+.22*k*sin(a),z+1.94*k,.024*k,.44*k,metal,n=4)
    post(x,y,z+2.5*k,.17*k,.23*k,metal,.01,8)
    post(x,y,z+2.72*k,.04*k,.06*k,gold)
    light(x,y,z+1.73*k,p*k*k,.24*k,(1,.361,.058))
def stair(x,y,z,n,width,step=.32,rise=.20):
    for i in range(n):
        # Continue the final support under the first landing paver. Without
        # the overlap there is a 1 mm gap between the two masonry courses.
        overlap=.024 if i==n-1 else 0.
        box(x,y+(i+.5)*step+overlap/2,z-.23,width,step-.002+overlap,(i+1)*rise+.218,pick(stone))
        box(x,y+(i+.5)*step-.014,z+(i+1)*rise-.06,width+.02,step-.014,.06,pick(slab),bevel=.012)
        for a in [-1,1]:
            u=x+a*width*.5
            box(u,y+(i+.5)*step,z-.24,.36,step+.005,(i+1)*rise+.54,pick(stone))
            box(u,y+(i+.5)*step,z+(i+1)*rise+.29,.47,step+.016,.12,slab[1],bevel=.024)
def arch(x0,y,z,half,drop,length,b,base):
    # curved soffit projected across a valley
    for i in range(33):
        a=i*pi/33;a2=(i+1)*pi/33
        x=x0+half*cos(a);v=x0+half*cos(a2);h=z-.7-drop*(1-sin(a));h2=z-.7-drop*(1-sin(a2))
        geo([(X,Y,Z) for Y in [y-b/2,y+b/2] for X,Z in [(v,h2),(x,h),(x,z-.04),(v,z-.04)]],[(0,1,2,3),(7,6,5,4),(1,0,4,5),(2,1,5,6),(3,2,6,7),(0,3,7,4)],pick(stone))
        for Y in [y-b/2,y+b/2]:
            def pt(t,r):return (x0+(half+r)*cos(t),z-.7-drop+(drop+r)*sin(t))
            geo([(X,dY,Z) for dY in [Y-.13,Y+.13] for X,Z in [pt(a2-.001,-.03),pt(a+.001,-.03),pt(a+.001,.43),pt(a2-.001,.43)]],[(0,1,2,3),(7,6,5,4),(1,0,4,5),(2,1,5,6),(3,2,6,7),(0,3,7,4)],pick(slab))
    for i in [-1,1]:
        x=x0+i*(half+length/2)
        box(x,y,base,length,b,z-base-.04,stone[0])
        wall(x-length/2,y-b/2,x+length/2,y-b/2,base,z-.21)
    for yy in [y-b/2,y+b/2]:
        box(x0,yy,z-.22,(half+length)*2,.49,.19,slab[4])
    box(x0,y,z-.16,(half+length)*2,b,.125,mortar)

def viaduct(centres,y,z,half,drop,length,b,base):
    for x in centres:
        arch(x,y,z,half,drop,length,b,base)
    # Adjacent arches share one pier. Keep the outside edges of the two
    # original supports, with just one exposed surface at the cap height.
    offset=half+length/2
    piers=[(centres[0]-offset,.76),(centres[-1]+offset,.76)]
    for left,right in zip(centres,centres[1:]):
        piers.append(((left+right)/2,right-left-2*offset+.76))
    cap_height=.32
    for x,width in piers:
        for yy in [y-b/2,y+b/2]:
            box(x,yy,base,width,.56,z-base-cap_height,stone[4])
            box(x,yy,z-cap_height,width+.15,.7,cap_height,slab[2])

def barrel(x,y,z):
    post(x,y,z,.296,.76,wood[2],n=12)
    for dz in [.08,.58,.74]:post(x,y,z+dz,.308,.043,metal,n=12)
def bench(x,y,z):
    for dy in [-.2,0,.2]:
        box(x,y+dy,z+.41,2,.18,.075,wood[2],bevel=.015)
    for dz in [.65,.84]:
        box(x,y+.29,z+dz,2,.065,.155,wood[1])
    for dx in [-.74,.74]:
        for dy in [-.22,.27]:
            post(x+dx,y+dy,z,.042,.93 if dy>0 else .42,metal)
        box(x+dx,y,z+.34,.09,.64,.07,metal)
def sign(x,y,z):
    post(x,y,z,.072,1.85,wood[0])
    for i in [0,1]:
        box(x,y-.09,z+1.22+i*.33,1.16,.15,.278,wood[2],bevel=.035)
        box(x-.24,y-.18,z+1.33+i*.33,.43,.02,.048,'F8CF80')
        for j in [-1,1]:
            beam((x+.09,y-.18,z+1.33+i*.33+.08*j),(x+.38,y-.18,z+1.33+i*.33),.03,'F8CF80',n=5)
def clock(x,y,z):
    post(x,y,z,.27,.24,cap,n=12)
    post(x,y,z+.24,.174,.51,metal,.12)
    post(x,y,z+.7,.085,2.22,metal)
    for i in [.23,.72,2.49]:post(x,y,z+i,.16,.082,bronze)
    beam((x,y-.18,z+3.04),(x,y+.14,z+3.04),.62,metal,n=28)
    beam((x,y-.193,z+3.04),(x,y-.181,z+3.04),.565,gold,n=28)
    beam((x,y-.202,z+3.04),(x,y-.194,z+3.04),.49,mat('FFDD94',1.1),n=28)
    for i in range(12):
        a=i*pi/6
        beam((x+.36*cos(a),y-.21,z+3.04+.36*sin(a)),(x+.45*cos(a),y-.21,z+3.04+.45*sin(a)),.023,cap,n=5)
    # Godot drives separate clock hands in world time.
    post(x,y,z+3.62,.12,.21,gold,.006)
def banner(x,y,z):
    post(x,y,z,.051,3.63,bronze);post(x,y,z+3.63,.093,.24,gold,.003)
    beam((x-.09,y,z+3.42),(x+1.03,y,z+3.42),.052,bronze)
    box(x+.53,y,z+1.64,.84,.041,1.78,'8E1A31')
    box(x+.53,y-.03,z+1.74,.84,.01,.063,gold)
    for a in range(4):
        q=a*pi/2
        def B(f):return(x+.53+.27*cos(f),y-.052,z+2.66+.37*sin(f))
        beam(B(q),B(q+pi/2),.024,gold)
    box(x+.53,y-.064,z+2.57,.12,.01,.18,gold)
# Original scenery, measured in metres
timber=palette('48323A 362636 694135 533136 472B2E',tex=True)
plaster=palette('E3C49D E4D4BA D09F80 CC9869 A4ADB4 D9B497',tex=True)
shingles=[palette(h,tex=True) for h in ['38506A 263853 334259 435574 334965','B35B3C 7D3933 94312E 9D4537 AB4F36','2E545C 275055 325560 487879 3A616C','61465A 773E43 643848 7A5456 794856']]
pane=[mat(c,k) for c,k in [('FFA745',1.9),('FF9237',1.8),('F8842E',1.0),('FFCF71',1.8),('466279',.09),('344560',.06)]]
gilt=mat('CA9655',.06,.32);coal=mat('241727',0,.54)
flame=mat('FF961E',7);heart=mat('FFDD75',27);spark=mat('FFC141',4)
ivory=mat('E2D3AB',tex=True)
def segment(p,q,width,m):
    u,v,w=p;X,Y,Z=q
    beam(p,q,width,m,n=5)
def frontwindow(x,y,z,width,height,lit):
    a=pick(pane[:4] if lit else pane[4:])
    box(x,y,z,width+.25,.14,height+.24,timber[1],bevel=.04)
    box(x,y-.079,z+.11,width,.04,height,a)
    for i in [-1,1]:
        box(x+i*width*.54,y-.125,z+.06,.092,.1,height+.12,timber[2])
        box(x+i*(width*.5+.23),y-.036,z+.1,.24,.09,height,pick(timber))
        for j in range(3):box(x+i*(width*.5+.23),y-.1,z+.17+j*(height-.18)/2,.28,.04,.05,bronze)
    box(x,y-.13,z+.1,.06,.07,height,coal)
    for dz in [.33,.69]:box(x,y-.132,z+.1+height*dz,width,.05,.046,coal)
    box(x,y-.09,z-.04,width+.42,.36,.115,pick(slab),bevel=.02)
street_fronts=[]
def house(x,y,z,w,d,n,pal,far=False):
    if not far:street_fronts.append((x,y,z,w,d,n,pal))
    h=n*2.69+.22; a=pick(plaster);t=pick(timber);k=w*.39
    box(x,y+d*.5,z,w,d,h,a)
    for dx in [-1,1]:
        for dy in [0,d]:
            box(x+dx*w*.49,y+dy,z,.19,.26,h+.16,t)
        for level in range(n):
            for j in range(2):
                yy=y+d*(.29+.46*j);u=x+dx*w*.5
                box(u,yy,z+level*2.69+.91,.06,.91,1.15,pick(pane))
                box(u+dx*.043,yy,z+level*2.69+.91,.048,.086,1.19,t)
                box(u+dx*.043,yy,z+level*2.69+1.49,.048,.99,.08,t)
    for a1 in range(n+1):
        box(x,y+d/2,z+a1*2.69,w+.23,d+.23,.18,t,bevel=.032)
        if a1>0:box(x,y+d/2,z+a1*2.69-.12,w+.13,d+.14,.08,wood[0])
    for j in range(n):
        count=3 if w>5.3 else 2
        for i in range(count):
            u=x+w*((i+.5)/count-.5);v=z+2.69*j
            if j==0 and i==count//2 and not far:
                box(u,y-.11,z,1.39,.2,2.31,t)
                for p in range(7):box(u+(p-3)*.156,y-.23,z+.05,.147,.12,2.11,pick(wood))
                for p in [.28,1.12,2.02]:box(u,y-.31,z+p,1.1,.04,.09,t)
                box(u,y-.29,z+1.38,.59,.07,.44,pane[0])
                for dx in [-.18,0,.18]:box(u+dx,y-.35,z+1.36,.04,.05,.5,t)
                box(u,y-.26,z,1.8,.88,.15,pick(slab),bevel=.03)
                light(u,y-.75,z+1.69,30,.4)
            elif far:box(u,y-.09,v+.96,.84,.11,1.1,pick(pane))
            else:
                frontwindow(u,y-.036,v+.76,.9,1.21,R(0,1)<.41)
                if j:
                    for sg in [-1,1]:
                        segment((u,y-.1,v+.12),(u+sg*w/count*.46,y-.1,v+.7),.083,t)
            box(u-w/count*.49,y-.05,v,.135,.22,2.79,t)
    roof=shingles[pal];z+=h
    # gable front
    for yy in [y,y+d]:
        geo([(x-w/2,yy,z-.2),(x+w/2,yy,z-.2),(x,yy,z+k)],[(0,1,2)],a)
        for dx in [-.35,-.18,0,.18,.35]:box(x+dx*w,yy-.008,z-.14,.13,.14,.14+k*(1-abs(dx)*2),t)
    if not far:frontwindow(x,y-.075,z+.23,.67,.8,True)
    W=w*.55
    for side in [-1,1]:
        def pt(r,b,e=0):return (x+side*r*W,y-.42+b*(d+.84),z+k*(1-r*1.1)+e)
        geo([pt(0,0),pt(1,0),pt(1,1),pt(0,1)],[(0,1,2,3)],roof[1])
        if not far:
            nr,nc=int(W/.29),int(d/.32)
            for i in range(nr):
                for j in range(nc+1):
                    l=max(0,(j-.5*(i%2))/nc);r=min(1,(j+1-.5*(i%2))/nc)
                    if l>=r:continue
                    b=i/nr;c=(i+1)/nr
                    col=pick(roof)
                    geo([pt(b,l,.01),pt(c,l,.082),pt(c,r,.082),pt(b,r,.01),pt(c,l,.002),pt(c,r,.002)],[(0,1,2,3),(1,4,5,2)],col)
            for i in range(1,nr+1):beam(pt(i/nr,0,.035),pt(i/nr,1,.035),.035,t,n=4)
        for b in [0,1]:
            beam(pt(0,b,.01),pt(1,b,.022),.145,t,n=7)
            beam(pt(0,b,.109),pt(1,b,.109),.071,roof[4],n=5)
        beam(pt(1,0),pt(1,1),.133,t)
    beam(pt(0,0,.09),pt(0,1,.09),.133,roof[4])
    box(x+w*.29,y+d*.63,z+k*.32,.71,.71,k*.71,stone[1])
    box(x+w*.29,y+d*.63,z+k*1.03,.88,.87,.18,slab[1],bevel=.031)
# A posed, tapered flame for the Blender preview. Godot uses the same rim
# position and scale to draw a flowing volume and its own short-lived embers.
coal_glow=mat('B84118',3.4)
flame_rim=mat('FF6919',2.9)
def posed_flame(x,y,z,k,i,a,b,amount,lean,bright):
    length=(.78 if i==0 else amount*(1.16 if i<5 else .8))*k
    radius=(.161 if i==0 else (.106 if i<5 else .073))*k
    angle=i*2.4
    offset=(0 if i==0 else (.092 if i<5 else .169))*k
    previous=None
    for j,r in enumerate([.88,1.,.91,.71,.58,.34,.21,.085,.006]):
        t=j/8
        rise=t*length
        tip=t*t*lean*k
        curl=sin(5*t+a*21)*.052*t*k
        u=x+cos(angle)*(1.-t*.32)*offset+tip+curl
        v=y+sin(angle)*(1.-t*.31)*offset+sin(t*6+b*17)*.028*t*k
        ring=[(u+cos(f*tau/8)*r*radius,v+sin(f*tau/8)*r*radius,z+rise) for f in range(8)]
        if previous:
            hue=flame_rim if j>6 else (flame if j>3 or i>4 else bright)
            geo(previous+ring,[(f,(f+1)%8,8+(f+1)%8,8+f) for f in range(8)],hue)
        previous=ring
firelist=[]
fire_scales={}
def brazier(x,y,z,scale=1,power=130):
    global part
    for dz,r,top,h,m in [(0,.32,.24,.14,cap),(.14,.19,.12,.23,metal),(.36,.095,.08,.45,metal),(.71,.14,.14,.09,gilt),(.78,.135,.38,.36,metal),(1.14,.41,.41,.065,bronze),(1.2,.31,.18,.084,coal_glow)]:
        post(x,y,z+dz*scale,r*scale,h*scale,m,top*scale,10)
    for i in range(8):
        dx=cos(i*pi/4);dy=sin(i*pi/4)
        beam((x+dx*.14*scale,y+dy*.14*scale,z+.82*scale),(x+dx*.39*scale,y+dy*.39*scale,z+1.34*scale),.026*scale,coal)
    keep=part;part='Flame / %02d'%len(firelist)
    firelist.append((part,x,y,z+1.22*scale))
    fire_scales[part]=scale
    for i in range(11):
        posed_flame(x,y,z+1.22*scale,scale,i,R(-.15,.15),R(-.14,.14),R(.21,.61),R(-.06,.14),pick([flame,heart,heart]))
    for i in range(7):
        dx,dy,dz,length=R(-.21,.23),R(-.18,.18),R(1.62,2.32),R(.018,.039)
        if i<3:post(x+dx*scale,y+dy*scale,z+dz*scale,.009*scale,length*scale,spark)
    part=keep
    ob=light(x,y,z+1.56*scale,power,.44,(1,.352,.049));ob.name='Fireside'
    return ob
def star(x,y,z,r,m=gilt):
    for i in range(8):
        a=i*pi/4; dx,dy=cos(a),sin(a);k=r*(.62 if i%2 else 1)
        geo([(x,y,z),(x+dx*k*.24-dy*r*.13,y+dy*k*.24+dx*r*.13,z),(x+dx*k,y+dy*k,z),(x+dx*k*.24+dy*r*.13,y+dy*k*.24-dx*r*.13,z)],[(0,1,2,3)],m)
    for i in range(32):
        a=i*pi/16;b=a+pi/16
        beam((x+r*cos(a),y+r*sin(a),z),(x+r*cos(b),y+r*sin(b),z),.035,m,n=5)
def crate(x,y,z,w=.82):
    box(x,y,z,w,w*.9,w*.89,wood[0],bevel=.03)
    for j in range(5):
        box(x+(j-2)*w/5,y-w*.45,z+.02,w*.19,.042,w*.82,pick(wood))
    for sg in [-1,1]:
        box(x+sg*w*.44,y,z,.087,w,.91*w,timber[2])
        box(x,y,z+.4*w+sg*w*.35,w+.02,w+.053,.095,wood[2])
    beam((x-w*.43,y-w*.5,z+.03),(x+w*.43,y-w*.5,z+w*.81),.071,wood[4],n=5)
def stall(x,y,z,c):
    box(x,y,z,3.76,1.36,.84,timber[2])
    for i in range(17):
        box(x+(i-8)*.22,y-.68,z,.201,.063,.86,pick(wood))
    for dx in [-1.78,1.78]:
        for dy in [-.73,.73]:post(x+dx,y+dy,z,.068,2.52 if dy<0 else 3.09,timber[1])
    for j in range(13):
        u=x+(j-6)*.322;ma=c if j%4<2 else ivory
        geo([(u+dx,v,h) for dx in [-.163,.163] for v,h in [(y+.98,z+3.18),(y-.34,z+2.64),(y-1.02,z+2.61),(y-1.02,z+2.39)]],[(0,1,5,4),(1,2,6,5),(2,3,7,6)],ma)
        # Each strip ends in a rounded scallop with a narrow ochre hem.
        def scallop(k):
            a=pi*k/6
            return (u-.161*cos(a),y-1.021,z+2.392-.162*sin(a))
        for k in range(6):
            geo([(u,y-1.021,z+2.394),scallop(k),scallop(k+1)],[(0,1,2)],ma)
            beam(scallop(k),scallop(k+1),.014,gilt,n=4)
        if j%2==0:
            beam((u-.161,y+.979,z+3.19),(u-.161,y-.34,z+2.651),.013,ivory,n=4)
            beam((u-.161,y-.34,z+2.651),(u-.161,y-1.028,z+2.619),.013,ivory,n=4)
    for side in (-1,1):
        u=x+side*1.78
        beam((u,y-.73,z+1.788),(u-side*.55,y-.73,z+2.463),.056,wood[0],n=5)
        for hz in (.11,.953,1.798,2.345):post(u,y-.73,z+hz,.089,.074,bronze,n=7)
    for hz in (.13,.726):box(x,y-.728,z+hz,3.565,.074,.078,timber[0],bevel=.012)
    box(x,y,z+.8,3.95,1.48,.13,wood[1])
    for i in range(4):
        u=x+(i-1.5)*.9
        box(u,y,z+.93,.83,1.15,.11,timber[1]);ma=pick(['D87927','C42F18','EAAF45','93A43D','A64851'])
        for j in range(4):
            for l in range(5):rock(u+(j-1.5)*.186,y+(l-2)*.193,z+1.024,.116,.104,R(.136,.27),ma,5)
    post(x+1.52,y-.89,z+1.82,.14,.36,glass);post(x+1.52,y-.89,z+2.18,.046,.46,timber[2])
    light(x+.92,y-.91,z+2,79,.39)
# Layered foliage. Thin clusters catch rim light on top of a dense crown.
maple=palette('7D2436 AD372C C95527 E9702B FF923C 9B2434 E6561E')
cedar=palette('16313F 21494D 275755 3F7262 618457 306653')
def shrub(x,y,z,r,pal=cedar,n=56):
    rock(x,y,z-r*.56,r*.81,r*.78,r*.97,pick(pal[:3]),8)
    for i in range(n):
        a=i*2.4;b=R(-.53,1.39);rr=r*R(.83,1.13)
        u=x+rr*cos(a)*cos(b);v=y+rr*sin(a)*cos(b);h=z+r*sin(b)*.79
        ma=pick(pal[1:] if b>0 else pal[:3]);q=r*R(.046,.146)
        for j in range(5):
            dx,dy,h0=R(-q,q),R(-q,q),R(-q,q)*.84
            w=q*R(.61,1.22)
            if j<3:
                geo([(u+dx+w*k,v+dy+w*g,h+h0+w*f) for k,g,f in [(-1,0,.33),(-.5,-.75,-.44),(.33,-.91,-.52),(1,.12,.23),(0,.71,.73)]],[(0,1,2,3,4)],ma)
def oak(x,y,z,h,colors=cedar,depth=1.,stair_axis=None):
    start=len(batches[part][0])
    post(x,y,z,h*.043,h*.66,timber[1],h*.024,8)
    for i in range(8):
        a=2.4*i;f=h*R(.16,.285)
        q=(x+cos(a)*f,y+sin(a)*f,z+h*(.55+.041*i))
        beam((x,y,z+h*.33),q,h*.025,timber[1],.062)
        shrub(*q,h*R(.15,.225),colors,106)
    shrub(x,y,z+h*.93,h*.214,colors,133)
    # Restrict depth near the rail bed without moving the trunk or its collider.
    if depth!=1.:
        vertices=batches[part][0]
        vertices[start:]=[(u,y+(v-y)*depth,w) for u,v,w in vertices[start:]]
    if stair_axis is not None:
        # The two 16-step flights climb through the lower canopy. Keep the
        # stair-facing crown behind the parapet, including 25 mm of wind.
        vertices=batches[part][0]
        side=1 if x>stair_axis else -1
        span=max((x-u)*side for u,v,w in vertices[start:])
        factor=min(1.,(abs(x-stair_axis)-1.27)/span)
        assert factor>0
        vertices[start:]=[(x+(u-x)*factor if (x-u)*side>0 else u,v,w) for u,v,w in vertices[start:]]
        assert min((u-stair_axis)*side for u,v,w in vertices[start:])>=1.269
def fir_pattern():
    return [(pick(pine),[(R(.74,1.1),pick(pine)) for _ in range(11)]) for _ in range(6)]
def fir(x,y,z,h):
    pattern=fir_pattern()
    if y>16.2:return
    post(x,y,z,h*.028,h*.85,'2C2531',.05)
    for j,(crown,tufts) in enumerate(pattern):
        r=h*(.237-.028*j);v=z+h*(.16+.13*j)
        post(x,y,v,.75*r,h*.29,crown,.026,9)
        for i,(length,colour) in enumerate(tufts):
            a=i*2.4+j;dx=cos(a);dy=sin(a);u=r*length
            geo([(x+dx*u*k-dy*r*b,y+dy*u*k+dx*r*b,v+c*r) for k,b,c in [(0,0,.99),(.39,-.38,.44),(.94,-.31,.07),(.85,-.09,.12),(1,0,-.14),(.93,.27,-.07),(.57,.41,.38)]],[(0,1,2),(0,2,3),(0,3,4),(0,4,5),(0,5,6)],colour)
def border(a,b,c,d,z,count,r=.54):
    for i in range(count):
        x=R(a,c);y=R(b,d);w=r*R(.55,1.13)
        shrub(x,y,z+.46*w,w,pick([cedar,leaves,grass,cedar]),24)
        for j in range(13):
            q=x+R(-w,w);u=y+R(-w,w);h=z+R(.22,.59)
            geo([(q-.043,u,z),(q+.04,u,z),(q+R(-.18,.18),u+.05,h)],[(0,1,2)],pick(grass))
            if j%5==0:rock(q,u,h-.04,.067,.061,.079,pick(flowers),4)
def vine(x,y,z,length):
    for i in range(9):
        u=x+R(-.66,.66)
        for j in range(int(length*R(.39,1.13)/.14)):
            u+=R(-.064,.064)
            w=R(.1,.186);h=z-.12*j;v=y+R(-.09,0)
            geo([(u-w,v,h),(u,v-.02,h-.24),(u+w,v,h),(u,v+.03,h+.075)],[(0,1,2,3)],pick(leaves+grass[:2]))
def terrain_height(x,y):
    return 0 if y< -3 else (2.4 if y<4 else 4.8 if y<14 else 8)
def on_stair(x,y):
    return any(abs(u-x)<2 and a-.2<y<b+.2 for u,a,b in [(-14,-7,-3),(20,-7,-3),(-10,0,4),(14,0,4),(-19,8.667,14),(12,8.667,14)])
# Wheel axle is parallel to north. Leave a full open channel between
# the cut-back landing and the upstream pilings of the freight bridge.
wx,wy,wz=5.04,-9.12,-.375
deck_y,deck_depth,deck_base=-14.,3.53,-.22
def clear_freight_deck(start):
    # Lower whole bank clusters, including attached foliage. Use the actual
    # crown and allow for the 9 mm wind sway along the river.
    verts=batches[part][0]
    cluster=verts[start:]
    reach=deck_depth/2+.01
    if min(v for _,v,_ in cluster)>deck_y+reach or max(v for _,v,_ in cluster)<deck_y-reach:
        return
    drop=max(h for _,_,h in cluster)-deck_base+.02
    if drop>0:
        verts[start:]=[(u,v,h-drop) for u,v,h in cluster]

part='01 / Streets | west + east'
# bank, southern boundary, northern boundary, height, stairs, top plaza span
for sg,start,first,second,third in [(-1,-20,-14,-10,-19),(1,-20,20,14,12)]:
    a,b=sorted((sg*8,sg*38))
    u,v=sorted((sg*8,sg*31))
    for j,(l,r,z) in enumerate([(-20,-3,0),(-3,4,2.4),(4,14,4.8),(14,26,8)]):
        x=[None,first,second,third][j]
        prev=[-3.2,0,2.4,4.8][j]
        box((a+b)/2,(l+r)/2,-4,b-a,r-l,z+3.91,rocks[3])
        box((a+b)/2,(l+r)/2,z-.19,b-a,r-l,.175,moss[0])
        wall(sg*8,l,sg*8,r,-3,z-.18)
        if j==0:
            wall(a,l,b,l,-3.4,-.18)
            rail(min(sg*8,sg*28),-19.7,max(sg*8,sg*28),-19.7,0,'wood')
        else:
            n=16 if j==3 else 12;w=3.3 if j!=3 else 2.9
            step=1/3
            for s1,s2 in [(a,x-w*.5),(x+w*.5,b)]:
                wall(s1,l,s2,l,prev-.1,z-.18)
                if abs(s2-s1)>1:
                    wall(s1,l,s2,l,z,z+.42)
                    for idx in range(int((s2-s1)/3.2)):
                        xx=s1+.62+idx*3.2
                        box(xx,l-.23,prev,.56,.46,z-prev+.54,stone[3],bevel=.032)
                        box(xx,l-.23,z+.48,.76,.65,.18,slab[1],bevel=.03)
                        if idx%2==0:vine(xx,l-.49,z+.41,2.56)
            stair(x,l-n*step,prev,n,w,step,.20)
            for dx in [-1,1]:
                for Y,Z in [(l-n*step,prev),(l,z)]:
                    X=x+dx*w*.5
                    box(X,Y,Z,.66,.66,.73,pick(stone),bevel=.045)
                    box(X,Y,Z+.69,.82,.82,.14,slab[2],bevel=.035)
            lamp(x+w*.5,l,z+.83,.78,168)
            brazier(x-w*.5,l-n*step,prev+.83,.77,91)
    floor(u,v,-17.3,-3,.018,sz=.395)
    floor(u,v,-3,4,2.417,sz=.405)
    floor(u,v,4,14,4.818,sz=.398)
    floor(u,v,14,20,8.018,sz=.431)
    for l,r,z in [(-20,-15.72,0),(-12.28,-3,0),(-3,4,2.4),(8.18,14,4.8),(14,15.41,8),(18.59,24,8)]:
        rail(sg*8,l,sg*8,r,z,kind='wood' if z==0 else 'iron')
    for j in range(105):
        x=sg*R(5.05,8.33);y=R(-22,25);w=R(.38,1.39)
        # Keep even the submerged bank stones out of the rotating buckets.
        # Move the entire rock and any attached shrub, preserving the random stream.
        if sg==1 and abs(y-wy)<.96+max(w*1.1,1.18):
            y=wy+copysign(.96+max(w*1.1,1.18),y-wy)
        z=min(-.05 if y<-3 else (2.4 if y<4 else 4),-2.21+1.2*(abs(x)-6))
        start=len(batches[part][0])
        rock(x,y,z-w*1.26,w,w*.89,w*1.34,pick(rocks))
        if j%4==0:shrub(x,y,z,.79,cedar,22)
        clear_freight_deck(start)
    for j in range(29):
        x=sg*R(29,39);y=R(-19,28);z=0 if y<-3 else (2.4 if y<4 else (4.8 if y<14 else 8))
        rock(x,y,z-1,3,2,R(1,5),pick(rocks),emit=y<=16.2);fir(x,y,z+1,R(5,14))
    for j in range(22):
        x=sg*R(7,38);y=R(-26,-19)
        rock(x,y,-4,R(1.4,3.6),2,R(2.7,5),pick(rocks));fir(x,y,-2,R(2.9,6.1))
    for a1,a2 in [(-19,-18),(19.6,20.5)]:
        border(u,a1,v,a2,0 if a1<0 else 8,23,.84)
flush()
part='02 / Crossing | lamp viaduct'
# Keep centre arch open to water
viaduct([0],6,4.79,6.41,5.42,1.59,4.22,-3.7)
floor(-8,8,3.92,8.08,4.819,pave,.34)
for y in [3.92,8.08]:
    wall(-7.93,y,7.93,y,4.808,5.342)
    for i in range(-2,3):
        x=i*3.59
        box(x,y,4.8,.73,.78,.87,stone[3],bevel=.061)
        box(x,y,5.58,.905,.89,.155,slab[1],bevel=.036)
        if abs(i)==1:vine(x,y-.34,5.27,1.69)
        if i==0:brazier(0,y,5.73,.50 if y<6 else .86,76 if y<6 else 174)
    for sg in [-1,1]:
        x=sg*7.27
        box(x,y,-3,1.23,1.05,8.04,stone[1])
        for k in range(20):
            r=R(1.14,1.24)
            box(x,y,-3+.401*k,r,r,.39,pick(stone),bevel=.025)
        for z in [-1,2,4.29]:box(x,y,z,1.43,1.39,.22,pick(slab),bevel=.048)
        for k in range(11):
            R(1.04,1.17);R(1.08,1.17);pick(stone)
            if y>6 or k<3 or k>=9:box(x,y,4.8+.314*k,1.044,1.044,.314,mortar,bevel=.018)
        for z in [5.17,7.9,8.23]:box(x,y,z,1.25,1.29,.19,pick(slab),bevel=.026)
        for t in range(7):
            post(x,y,8.36+.2*t,.914-.117*t,.214,pick(shingles[2]),.762-.117*t,4)
        post(x,y,9.74,.073,.38,gilt,.021)
        yy=y+(.60 if y<6 else -.60)
        beam((x,y,7.8),(x,yy+(yy-y)*.8,7.8),.058,bronze)
        yy=yy+(yy-y)*.58
        post(x,yy,7.023,.21,.48,glass);post(x,yy,7.51,.31,.28,metal,.06);post(x,yy,6.94,.244,.085,gilt)
        light(x,yy,6.76,114,.33)
        if y<6:
            # Banners now hang from the outer wall below the bridge deck.
            box(x,y-.739,3.11,.676,.057,2.04,'7C1433')
            beam((x-.47,y-.739,5.15),(x+.47,y-.739,5.15),.044,bronze)
            for dx in [-.304,.304]:box(x+dx,y-.78,3.16,.029,.03,1.94,gold)
            for a in range(4):
                def G(p):return(x+.226*cos(p),y-.788,4.276+.436*sin(p))
                beam(G(a*pi/2),G((a+1)*pi/2),.021,gold,n=4)
            vine(x+.65*sg,y-.617,4.32,2.22)
        light(sg*6.18,3.21,.3,130,.71,(.99,.29,.059))
for sg in [-1,1]:
    x=7.27*sg
    # elevated iron arcs over crossing
    for zz,rr in [(7.68,1.38),(8.04,1.34)]:
        def archpt(i):return (x,6+1.94*cos(i*pi/20),zz+rr*sin(i*pi/20))
        for i in range(20):beam(archpt(i),archpt(i+1),.094,metal,n=7)
        for i in range(1,20):post(*archpt(i),.031,.32,bronze)
    post(x,6,9.27,.11,.73,gilt,.04)
    beam((x-.16,6,9.36),(x+.16,6,9.36),.434,gilt,n=12)
    for d in [-1,1]:beam((x+d*.17,6,9.36),(x+d*.18,6,9.36),.307,pane[0],n=12)
    for i in range(34):
        box(-7.8+i*.47,6+sg*1.47,4.824,.45,.11,.011,pick(slab))
star(0,6,4.85,1.16)
part='03 / Skywalk | hill line'
viaduct([-6,0,6],17,7.99,2.47,3.6,.54,3.22,-3.5)
floor(-8,8,15.4,18.6,8.018,slab,.39)
for y in [15.45,18.55]:
    if y<18:rail(-8,y,8,y,8.04,h=.79)
    else:
        for d in [-1,1]:rail(d*5.37,y,d*8,y,8.04,h=.79)
    for x in [-6,6]:lamp(x,y,8.04,.8,135)
for x in [-9,9]:
    bench(x,18.73,8.03)
viaduct([i*9.5 for i in range(-4,5)],24,9.14,4.03,4,.73,3.35,-3.5)
for d in [-1,1]:rail(d*5.4,22.22,d*40,22.22,9.13,h=.62)
for y in [23.32,24.68]:box(0,y,9.14,84,.16,.22,metal)
for i in range(150):box(i*.56-42,24,9.09,.25,2,.11,wood[0])
part='03b / Night train'
patina=palette('244452 37525D 47736E 315765 33596B')
# A continuous aisle through the boarding car and the next gangway.
# Only the outer skin spans the window bays. Keep the random glass draws
# below in their original order so the rest of the street is unchanged.
def cabin_window(x,i):
    return (x==3.8 and i>3) or (x==11.4 and i<3)

def cabin(lo,hi,windows):
    mid=(lo+hi)/2
    w=hi-lo
    box(mid,24,9.51,w,2.63,.12,wood[2])
    box(mid,25.24,9.63,w,.15,2.52,'643240')
    box(mid,22.76,9.63,w,.15,.63,'643240')
    box(mid,22.76,11.42,w,.15,.73,'643240')
    edge=lo
    for u in windows:
        end=u-.39
        if end>edge:box((edge+end)/2,22.76,10.26,end-edge,.15,1.16,'643240')
        edge=u+.39
        # Thin wooden sash, with a clear view to the opposite window.
        for sign in (-1,1):
            if u+sign*.365>lo:box(u+sign*.365,22.665,10.26,.058,.102,1.16,timber[2])
        box(u,25.126,10.31,.90,.082,1.23,wood[0])
        box(u,25.073,10.38,.78,.036,1.08,pane[2])
        box(u,25.046,11.19,.78,.021,.035,patina[0])
    if edge<hi:box((edge+hi)/2,22.76,10.26,hi-edge,.15,1.16,'643240')
    box(mid,25.08,9.63,w,.19,.67,patina[1])
    box(mid,24.95,10.25,w,.115,.05,gilt)
    box(mid,24.94,11.60,w,.081,.04,tiny)

for x in [-19,-11.4,-3.8,3.8,11.4,19]:
    if x==3.8:
        box(x-2.33,24,9.51,2.86,2.63,2.64,'643240',bevel=.1)
        cabin(x+.90,x+3.76,[x+.99,x+1.98,x+2.97])
        box(x,24,11.73,1.82,2.63,.42,'643240')
        box(x+3.8,24,9.51,.08,2.54,.12,metal)
        for y in (22.88,25.12):box(x+3.8,y,9.63,.08,.12,2.48,metal)
    elif x==11.4:
        cabin(x-3.76,x-.39,[x-2.97,x-1.98,x-.99])
        box(x+1.685,24,9.51,4.15,2.63,2.64,'643240',bevel=.1)
    else:box(x,24,9.51,7.52,2.63,2.64,'643240',bevel=.21)
    box(x,24,12.09,7.53,2.81,.49,metal,bevel=.21)
    for dz in [9.92,10.22,11.78]:
        if x==3.8:
            for d in (-1,1):box(x+d*2.33,22.673,dz,2.85,.04,.068,gilt)
        elif x==11.4:box(x,22.673,dz,7.51,.04,.068,gilt)
        else:box(x,24,dz,7.51,2.69,.068,gilt)
    for i in range(7):
        if (x==3.8 and i in (2,3)) or cabin_window(x,i):
            pick(range(6))
            continue
        box(x+i*.99-2.97,22.66,10.48,.79,.094,.97,timber[2],bevel=.054)
        box(x+i*.99-2.97,22.593,10.55,.66,.058,.82,pick([pane[4],pane[2],pane[4],pane[2],pane[0],pane[1]]))
        box(x+i*.99-2.97,22.55,11.16,.66,.04,.047,metal)
    for dx in [-2.6,2.6]:
        if (x,dx) in [(3.8,2.6),(11.4,-2.6)]:continue
        beam((x+dx,23,9.56),(x+dx,25,9.56),.41,metal,n=12)
# Keep the leading car and its detail in a single movable group.
copper=palette('836138 93653C A77443 F2CE8C B98E59')
state=rnd.getstate()
part='03b / Night train'
for x in [-19,-11.4,-3.8,3.8,11.4,19]:
    box(x,24,12.51,6.61,1.316,.22,patina[1],bevel=.105)
    for i in range(12):
        u=x+(i-5.5)*.559
        box(u,24,12.735,.094,1.181,.055,patina[0],bevel=.018)
        if x==3.8 and abs(u-x)<.8:continue
        for h in [9.99,11.67]:beam((u,22.64,h),(u,22.57,h),.021,copper[2],n=6)
    for i in range(7):
        if x==3.8 and i==3:continue
        u=x+i*.99-2.97
        if x==3.8 and abs(i-3)==1:
            u=x+(i-3)*1.16
            if i==2:
                box(u,22.66,10.48,.49,.094,.97,timber[2])
                box(u,22.593,10.55,.39,.058,.82,pane[4])
            for h in (10.261 if i==4 else 10.461,11.404):
                box(u,22.55,h,.506,.158,.068,copper[2],bevel=.012)
            continue
        sill=10.261 if cabin_window(x,i) else 10.461
        box(u,22.55,sill,.816,.172,.066,copper[2],bevel=.012)
        box(u,22.552,11.404,.852,.158,.083,timber[2],bevel=.017)
        if not cabin_window(x,i):box(u-.131,22.529,10.51,.024,.037,.866,patina[0])
        if i==3:
            box(u,22.623,9.677,.92,.049,.773,wood[0])
            box(u,22.6,9.903,.6,.041,.268,patina[1])
            for j in (-1,1):post(u+.392*j,22.55,9.674,.023,1.76,gilt,n=5)
        else:box(u,22.635,9.66,.776,.087,.17,'4A2936',bevel=.015)
    for j in [-1,1]:
        post(x+3.628*j,22.671,9.545,.066,2.47,bronze,n=8)
        box(x+3.608*j,24,12.166,.242,2.85,.243,patina[0],bevel=.069)
        for x1 in [x+2.73*j,x+2.12*j]:
            beam((x1,22.78,9.64),(x1,22.51,9.64),.352,metal,n=14)
            beam((x1,22.498,9.64),(x1,22.474,9.64),.181,copper[0],n=12)
    box(x,22.701,9.48,7.33,.267,.17,metal,bevel=.033)
box(23.127,24,9.518,.856,2.38,2.495,patina[0],bevel=.225)
for y in (23.174,24.826):
    beam((23.54,y,10.76),(23.631,y,10.76),.226,copper[3],n=10)
    beam((23.631,y,10.76),(23.671,y,10.76),.181,glass,n=10)
# The new stop is built out over the river, independent of the random stream
# for the rest of the town. Keep a sightline from the stairs to the door.
def skywalk_stop():
    deck=9.6
    south=18.2
    landing=south+8/3
    stair(0,south,8.,8,3.6,1/3,.20)
    for j in range(8):
        for i in range(6):
            box((i-2.5)*.53,south+j/3-.013,8.02+j*.2,.522,.073,.154,pick(stone),bevel=.012)
            box((i-2.5)*.53,south+(j+.5)/3-.02,8.194+j*.2,.526,.323,.023,pick(slab),bevel=.009)
        for sign in (-1,1):
            x=sign*1.8
            post(x,south+(j+.5)/3,8.59+j*.2,.084,.49,patina[0],n=8)
            box(sign*1.21,south+j/3+.04,8.218+j*.2,.19,.07,.012,gilt)
    box(0,21.5,8.45,10.8,1.7,1.03,timber[0])
    floor(-5.4,5.4,landing,22.35,deck+.018,slab,.34)
    for i in range(-17,18):
        box(i*.305,22.067,deck+.028,.289,.187,.012,gold)
        for dx in [-.08,.08]:post(i*.305+dx,22.067,deck+.04,.028,.006,bronze,n=6)
    for side in (-1,1):
        x=side*3.66
        beam((side*1.8,18.26,9.02),(side*1.8,20.8,10.55),.078,gilt)
        for y,z in [(18.27,8.02),(20.78,9.62)]:
            box(side*1.8,y,z,.55,.53,.91,patina[0],bevel=.054)
            for dz in [0,.63,.84]:box(side*1.8,y,z+dz,.59,.57,.081,gilt,bevel=.018)
            post(side*1.8,y,z+.94,.173,.35,glass,n=8)
            post(side*1.8,y,z+1.29,.247,.17,metal,.062,n=8)
            post(side*1.8,y,z+1.45,.055,.105,gilt,.01)
        light(side*1.8,20.78,10.78,118,.25)
        box(x,19.67,7.69,3.55,2.58,1.81,stone[0])
        wall(x-1.72,18.43,x+1.72,18.43,8.06,9.43)
        floor(x-1.74,x+1.74,18.5,landing,9.618,slab,.38)
        rail(side*5.36,18.58,side*5.36,22.19,deck,h=.84)
        rail(side*1.45,22.20,side*5.36,22.20,deck,h=.67)
        for u in [x-1.32,x+1.32]:
            for y in [18.75,20.34]:
                box(u,y,9.57,.168,.168,2.64,patina[0],bevel=.02)
                for z in [9.64,9.95,11.59,12.04]:
                    box(u,y,z,.235,.235,.075,gilt,bevel=.02)
                beam((u,y,11.41),(u+copysign(.55,x-u),y,12.04),.068,patina[2])
                beam((u,y,11.57),(u,y+copysign(.52,19.6-y),12.04),.063,patina[2])
        # Copper seams, curved teal tiles and a brass ridge cap.
        box(x,19.52,12.04,3.51,2.43,.15,patina[0],bevel=.06)
        for sign in (-1,1):
            for j in range(5):
                y=19.52+sign*(j+.5)*.251
                z=12.66-.47*((j+.5)/5)**1.52
                for i in range(12):
                    box(x+(i-5.5)*.30,y,z,.29,.30,.13,pick(shingles[2]),bevel=.022)
                for dx in [-1.77,-.89,0,.89,1.77]:
                    def tip(k):return (x+dx,19.52+sign*k*.251,12.79-.47*(k/5)**1.52)
                    beam(tip(j),tip(j+1),.042,gilt)
            box(x,19.52+sign*1.26,12.155,3.68,.095,.11,bronze,bevel=.035)
            post(x+sign*1.71,19.52,12.67,.103,.41,gilt,.017,n=8)
        beam((x-1.88,19.52,12.755),(x+1.88,19.52,12.755),.096,patina[0],n=8)
        # Framed enamel boards, with the lettering set in Godot.
        box(x,18.35,11.37,3.11,.14,.69,bronze,bevel=.044)
        box(x,18.26,11.41,3.015,.062,.607,patina[0],bevel=.035)
        for sign in (-1,1):
            beam((x+sign*1.379,18.23,11.7),(x+sign*1.379,18.19,11.7),.076,tiny,n=4)
        if side<0:
            box(x,19.62,9.61,2.63,1.74,2.46,timber[2])
            frontwindow(x,18.689,10.04,1.84,1.18,True)
            for i in [-1,1]:box(x+.48*i,18.543,10.14,.042,.058,1.2,bronze)
            box(x,18.41,10.,2.63,.49,.135,wood[1],bevel=.047)
            box(x,18.16,9.977,2.67,.07,.069,gold)
        else:
            bench(x,19.55,9.62)
            for j in [-1,1]:
                post(x+.92*j,19.04,11.19,.135,.39,pane[3],n=8)
                post(x+.92*j,19.04,11.58,.195,.14,gilt,.06,n=8)
                post(x+.92*j,19.04,11.71,.019,.36,bronze)
            light(x,19.25,11.27,72,.28)
        box(x,18.27,9.43,3.38,.45,.28,timber[2],bevel=.036)
        for i in range(8):box(x+(i-3.5)*.424,18.024,9.43,.038,.063,.306,gilt)
        for i in range(39):
            u=x+R(-1.54,1.54);v=R(18.16,18.39)
            rock(u,v,9.71,.14,.12,.17,pick(leaves))
            if i%2:rock(u,v-.067,9.84,.084,.084,.116,pick(flowers),5)
        for u in [x-1.4,x+1.4]:
            beam((u,18.36,8.23),(u,22.13,9.39),.18,timber[1])
            beam((u,19.45,8.63),(u,22.13,7.33),.12,patina[0])
part='03 / Skywalk | hill line'
skywalk_stop()
# Recessed vestibule and two separately animated sliding panels.
part='03b / Night train'
# The departing train is seen from behind. A brass frame, two red tail
# lamps and an upper window remain legible as the car recedes.
box(-22.765,24.,9.64,.11,1.29,2.31,gilt,bevel=.05)
box(-22.835,24.,9.69,.052,1.16,2.2,patina[0],bevel=.032)
box(-22.87,24.,10.53,.044,.85,.94,pane[3],bevel=.02)
for side in (-1,1):
    y=24.+.997*side
    beam((-22.74,y,10.24),(-22.89,y,10.24),.195,patina[0],n=12)
    beam((-22.89,y,10.24),(-22.94,y,10.24),.156,gilt,n=12)
    beam((-22.94,y,10.24),(-22.97,y,10.24),.122,mat('FF301B',6.4),n=12)
# Level brass threshold and a lit vestibule. The right jamb ends at
# the outside wall. The aisle turns east behind it at north = 23.70.
box(3.8,23.835,9.51,1.80,2.96,.12,wood[2])
box(3.8,22.46,9.605,1.78,.202,.032,gilt)
box(3.8,25.24,9.63,1.80,.15,2.10,timber[1])
box(3.8,25.12,10.17,1.54,.105,1.37,wood[0])
box(3.8,25.045,10.24,1.40,.054,1.22,pane[2])
box(3.8,24.996,11.18,1.42,.045,.044,patina[0])
box(3.8,24.996,10.24,.042,.045,1.22,patina[0])
box(3.8,25.056,9.63,1.80,.22,.60,patina[1])
box(3.8,24.92,10.19,1.80,.09,.047,gilt)
box(3.8,24.94,11.60,1.80,.081,.04,tiny)
for side in [-1,1]:
    box(3.8+side*.86,22.602,9.63,.095,.147,2.12,gilt)
    box(3.8+side*.86,22.766,9.63,.11,.19,2.08,timber[1])
    post(3.8+side*.83,25.014,9.63,.034,1.99,gilt,n=8)
box(3.8,22.58,11.715,1.89,.219,.15,patina[0])
box(3.8,22.468,11.751,.83,.041,.044,tiny)
for side,part in [(-1,'LeftDoor'),(1,'RightDoor')]:
    x=3.8+side*.398
    # The moving door has a real glazed opening as well. The passing
    # passenger stays visible through it as the panel slides over the sash.
    box(x,22.478,9.62,.795,.092,.91,patina[0])
    box(x,22.478,11.432,.795,.092,.283,patina[0],bevel=.016)
    for jamb in (-1,1):
        box(x+jamb*.334,22.478,10.53,.127,.092,.902,patina[0])
        box(x+jamb*.29,22.42,10.53,.04,.037,.902,gilt)
    for h in (10.48,11.432):box(x,22.42,h,.62,.037,.05,gilt)
    for z in [9.8,10.31,11.58]:box(x,22.42,z,.74,.048,.044,copper[3])
    post(x-side*.318,22.366,10.129,.032,.426,gilt)
rnd.setstate(state)
part='04 / Freight bridge | tide level'
for i in range(64):
    x=i*.25-7.875
    box(x,deck_y,deck_base,.239,deck_depth,.24,pick(wood),bevel=.012)
for y in [-15.59,-12.41]:
    rail(-8,y,-2.93,y,0,'wood',.72)
    rail(2.93,y,8,y,0,'wood',.72)
    box(0,y,-.49,16.6,.24,.37,timber[1])
    for x in [-7.88,-4,0,4,7.88]:
        if x==0:
            post(x,y,-3,.2,2.88,timber[2])
            continue
        post(x,y,-3,.2,4.11,timber[2])
        for z in [-.69,.44,.87,1.03]:post(x,y,z,.213,.07,bronze)
        if abs(x)<7:
            for dx in [-2,2]:beam((x,y,-2.3),(x+dx,y,-.37),.146,wood[0])
        if abs(x)==4 and y>-14:lamp(x,y,1.1,.76,142)
for x in [-8.29,8.29]:brazier(x,-15.76,0,.93,137)
# A low unloading bay between the bridge's two rows of pile caps. The road
# passes through its middle; the lamps leave two shoulder-widths of clearance.
state=rnd.getstate()
rnd.seed(5819)
for i in range(24):
    u=(i-11.5)*.25
    for d in [-1,1]:
        box(u,-14+2.426*d,-.22,.239,1.301,.24,pick(wood),bevel=.014)
        for h in [1.95,2.8]:
            post(u,-14+h*d,.022,.021,.013,bronze,n=5)
for d in [-1,1]:
    v=-14.+2.91*d
    box(0,v,-.42,6.38,.24,.23,timber[2],bevel=.032)
    beam((-2.94,v,.11),(2.94,v,.11),.064,timber[1],n=6)
    for i in [-1,1]:
        u=2.907*i
        rail(u,-14.+1.59*d,u,v,.029,'wood',.68)
        post(u,v,-2.88,.18,3.86,wood[0],n=9)
        for z in [-.4,.084,.649,.831]:post(u,v,z,.188,.053,bronze,n=9)
        beam((u,v,-1.92),(u-i*2.39,v,-.33),.126,wood[3])
        post(i*1.09,v,-2.94,.115,2.91,timber[2],n=6)
        post(i*1.36,v,.001,.061,.566,timber[2],n=8)
        for u0,u1 in [(0,1.36),(1.36,2.91)]:
            for k in range(8):
                def rope(t):
                    h=(u0+(u1-u0)*t)/2.91
                    return (h*2.91*i,v,.44+.343*h-.469*t*(1-t))
                beam(rope(k/8),rope((k+1)/8),.027,slab[0],n=6)
    post(0,v,0,.053,.494,timber[2],n=6)
for d in [-1,1]:
    u=d*2.08
    box(u,-12.92,.026,.79,.79,.102,slab[3],bevel=.03)
    brazier(u,-12.92,.127,.83,96)
    crate(d*2.382,-11.751,.02,.716)
    box(d*2.19,-16.474,.023,1.218,.538,.318,wood[1],bevel=.021)
    for a in [-.48,.48]:box(d*2.19+a,-16.47,.016,.065,.608,.357,timber[0])
    for j in range(5):
        shrub(d*2.19+(j-2)*.244,-16.47,.43,R(.173,.328),cedar,22)
    for j in range(28):
        x=R(1.58,2.82)*d;y=R(-16.71,-16.45);h=R(.47,.746)
        post(x,y,.304,.011,h-.284,grass[1],n=4)
        rock(x,y,h,.053,.062,.066,pick(flowers),4)
    for j in range(18):
        box(R(.75,2.62)*d,R(-16.18,-13.92),.021,R(.044,.133),.062,.009,pick(autumn),R(-pi,pi))
star(0,-14.14,.043,1.105)
rnd.setstate(state)
flush()
part='05 / Brook'
water=mat('165767',0,.14);bs=water.node_tree.nodes.get('Principled BSDF');bs.inputs['Metallic'].default_value=.42;bs.inputs['IOR'].default_value=1.51
verts=[];qs=[]
for j in range(501):
    y=-34+j*.133
    for i in range(61):R(-.009,.009)
del verts,qs  # animated brook surface is supplied by the runtime
for i in range(580):
    x=R(-6.7,6.7);y=R(-24,22)
    R(.12,.52);R(.02,.061);rnd.randrange(4);R(-.106,.106)
for y in [-17,-8,1,12,20]:
    light(0,y,1.05,245,1.64,(.18,.56,1))
# Consume the former scatter seeds only, so every subsequent building, lamp
# and floor block keeps its authored variation. The rail garden is a new pass.
for _ in range(24):
    R(-4,4);R(25,32);R(6,15);fir_pattern()
for j in range(3):
    for i in range(15):
        x=(i-7)*7.5+R(-1,1);y=36.4+j*7+R(-.9,1.8);z=R(6,11)+2.5*j
        box(x,y+3.5,-4,8,8,z+4,rocks[3])
        house(x,y,z,R(5.1,7.45),6,pick([2,3,4]),pick([0,1,2,3]),True)
for i in range(51):
    x=R(-58,58);y=R(52.4,68.4)
    rock(x,y,-3,10,6,R(15,40),pick(rocks))
flush()
# Street fronts
part='06 / Station square'
building(295517,21,7.81,4.819,12.32)
building(295496,-23.79,-8.78,.021,9.92)
building(294805,-26,6.39,4.82,6.27)
for x,y,z,p in [(21,7.69,7.22,147),(17,8.31,7.04,94),(25,8.31,7.04,114),(-24,-9,2.04,97),(-26,5.9,6.9,94)]:
    light(x,y,z,p,1.1)
clock(17.35,7.57,4.849);banner(24.66,7.11,4.84)
for x in [18.3,23.7]:lamp(x,7.31,4.84,.99,148)
for x in [9.21,26.8,-21.8]:lamp(x,4.5,4.829,.94,157)
star(21,5.12,4.85,1.18)
bench(24.9,4.98,4.84);bench(9.78,8.42,4.84)
house(30.1,6.28,4.81,5.59,5.71,3,2);house(-12.36,9.67,4.82,6.27,4.17,2,0)
house(-31.89,5.86,4.81,5.02,6.21,2,1)
house(24.88,-.84,2.42,6.11,4.25,1,3)
house(-23.23,-1.32,2.41,6.28,4.39,2,2)
house(-29.47,-1,2.4,5.44,4.16,1,1)
house(-32.08,-10.18,.02,5.99,6.28,2,0)
house(27.12,-10,.02,7.57,6.4,2,0);house(33.87,-8.3,.02,5.47,4.51,1,1)
for i in [-1,1]:
    for x in [23,30]:house(x*i,16.25,8,6.39,5.57,2,pick([0,1,2,3]))
    for x in [15,36.7]:oak(x*i,19.4,8,6.4,depth=.75)
for x,y,z,h,pal in [(-8.83,-6.23,0,4.93,maple),(-17.97,-4.88,0,5.96,cedar),(-17.27,2.69,2.4,4.55,maple),(-8.53,12.22,4.8,5.91,maple),(-17.01,10.85,4.8,5.51,cedar),(9.28,11.58,4.8,5.34,maple),(27.09,9.22,4.8,7.9,maple),(10.37,1.56,2.4,3.76,cedar),(18.1,1.85,2.4,4.38,maple),(23.1,-18.92,0,4.41,maple),(-15.26,-18.14,0,3.75,maple),(-29.43,-17.89,0,5.6,cedar),(10.14,-19.09,0,2.61,cedar)]:
    oak(x,y,z,h,pal,stair_axis={-17.01:-19.,9.28:12.}.get(x))
for p in [(-9.8,-9.17,-8.43,-3.91,0,14),(-17.4,-6.6,-16.2,-4.1,0,6),(-20,1.2,-12.4,3.41,2.43,24),(-9,9.74,-8.2,13,4.82,9),(8.37,9.08,9.8,13.3,4.82,13),(25.81,5.6,28,9.4,4.82,13),(9.14,1.7,11.72,3.1,2.42,10),(17.36,.47,19.78,3.21,2.42,13),(14.2,-18.45,21,-17.22,.05,13),(-22.4,-18.4,-13.3,-17.28,.04,13)]:
    border(*p)
for i in range(700):
    x,y,z=pick([(-10,-6,.049),(-16,-6,.049),(-16,2,2.451),(10,10,4.852),(-11,8,4.852),(18,1,2.451),(24,4,4.852),(-15,-16,.052),(20,-17,.052)])
    u=x+rnd.gauss(0,1.8);v=y+rnd.gauss(0,1.09)
    ww,dd,ma,rot=R(.05,.152),R(.03,.082),pick(autumn),R(-3,3)
    if abs(u)>8.23 and abs(terrain_height(u,v)-z)<.1 and not on_stair(u,v):
        box(u,v,z-.016,ww,dd,.006,ma,rot)
part='07 / Night market'
star(-23,-12,.053,1.96)
stall(-18.01,-8.92,.039,'B13B31');stall(-29.52,-12.55,.04,'296163')
stall(-26.6,-17.11,.03,'2F646E');stall(16.04,-5.07,.04,'894346')
brazier(-25.78,-10.49,.025,1.12,166);lamp(-20.39,-11.04,.034,1.05,195)
lamp(-12.27,-16.35,.025,1.04,165);lamp(-9.26,-10.91,.03,.95,98)
sign(-11.45,-7.22,.027);sign(-17.22,6.98,4.83);sign(10.94,7.43,4.83);sign(17.04,-10.28,.03)
for p in [(-26.42,-9.48,0),(-27.08,-9.54,.01),(-21,-9.51,0),(-15.71,-9.21,0),(-27.53,-14.16,0),(-11.84,-17.16,0),(-10.83,-17.16,0),(11.81,-16.45,0),(12.53,-16.43,0),(23.15,-11,0),(-15.34,8.84,4.82),(-14.49,9,4.82)]:
    barrel(*p)
for p in [(-26.51,-10.09,.03),(-28.84,-11,.03),(-16,-8,.03),(-11.87,-8.22,.03),(-19.34,-16.56,.03),(13.43,-16.61,.02),(14.31,-16.44,.02),(13.52,-16.61,.74),(28.77,-10.41,.03),(17.11,8.11,4.83)]:
    crate(*p)
# pennants strung between shops
def flags(a,b):
    def at(t):return Vector(a).lerp(Vector(b),t)-Vector((0,0,3.6*t*(1-t)))
    for i in range(22):
        v=at(i/22);w=at((i+1)/22)
        beam(v,w,.017,timber[2],n=4)
        if i%4==0:
            post(*[v.x,v.y,v.z-.31],.116,.28,pane[0],n=6)
        else:geo([tuple(v.lerp(w,.1)),tuple(v.lerp(w,.91)),tuple(v.lerp(w,.5)-Vector((0,.046,.41)))],[(0,1,2)],pick(['9B2836','366E6C','E0AD58','7F3E50']))
flags((-28,-9,4.23),(-17,-8.6,3.88))
flags((-15,9.34,9.12),(-8,8.01,8.32))
flags((10.37,-4,3.84),(18.02,-3.46,4.12))
flush()
part='08 / Mill and race'
house(11.29,-9.1,.03,5.76,4.53,1,1)
# Leave a rebate below the planks for the north bearing and axle end.
box(7.38,-6.49,-.31,3.76,3.02,.34,timber[2])
box(wx,-6.24,-.31,.92,2.52,.34,timber[2])
for x in [4.69,7.43]:
    for y in [-5.41,-7.34 if x<5 else -7.68]:post(x,y,-3,.15,3.25,wood[0])
for j in range(16):box(6.92,-7.9+j*.187,.032,4.68,.174,.059,pick(wood))
rail(4.69,-7.87,4.69,-5.09,.07,'wood')
rail(4.69,-5.12,8.61,-5.12,.07,'wood')

# A stationary trestle on the bridge side and a shorter pier under the mill
# landing. Build actual open bearings so only the spindle turns in the bore.
part='MillFrame'
south,north=wy-1.25,wy+1.23
def collar(y,depth,bore,outer_profile,material):
    vertices=[]
    for end in [y-depth/2,y+depth/2]:
        for outer in [False,True]:
            for i in range(16):
                a=tau*i/16
                u,v=cos(a),sin(a)
                r=outer_profile if outer else bore
                if isinstance(r,tuple):
                    u,v=u/max(abs(u),abs(v)),v/max(abs(u),abs(v))
                    u*=r[0];v*=r[1]
                else:
                    u*=r;v*=r
                vertices.append((wx+u,end,wz+v))
    polys=[]
    for i in range(16):
        j=(i+1)%16
        polys.extend([(i,i+16,j+16,j),(32+i,32+j,48+j,48+i),
                      (16+i,48+i,48+j,16+j),(i,j,32+j,32+i)])
    geo(vertices,polys,material)

def bearing(y,half):
    collar(y,.40,.305,(half,.36),timber[2])
    collar(y+.008,.474,.198,.305,metal)
    collar(y-.254,.05,.198,.342,bronze)
    for dx in [-half+.075,half-.075]:
        box(wx+dx,y,wz-.367,.084,.418,.745,metal,bevel=.012)
        for h in [-.237,.237]:
            beam((wx+dx,y-.205,wz+h),(wx+dx,y-.249,wz+h),.046,gilt,n=6)

bearing(north,.43)
box(wx,north,wz-.60,.92,.54,.24,wood[0],bevel=.025)
post(wx,north,-3.55,.256,3.55+wz-.60,timber[2],n=10)
beam((wx,north,-1.86),(wx,-7.02,-.27),.123,wood[0],n=6)

bearing(south,.53)
# A continuous sill supports the split bearing block. Both knee braces
# take load to driven piles. The long end is housed in the masonry bank.
box(wx+.53,south,wz-.625,4.74,.46,.265,timber[2],bevel=.024)
for sign_x in [-1,1]:
    x=wx+1.48*sign_x
    end=wx+(-1.84 if sign_x<0 else 2.90)
    inner=wx+.53*sign_x
    box((end+inner)/2,south,wz-.36,abs(end-inner),.39,.49,wood[2],bevel=.024)
    box(x,south,-3.6,.38,.385,3.6+wz-.625,timber[2])
    box(x,south,wz+.13,.38,.385,.245,wood[1],bevel=.032)
    box(x,south,wz+.36,.43,.43,.078,bronze,bevel=.025)
    box(x,south,-3.62,.74,.74,1.19,stone[0],bevel=.045)
    box(x,south,-2.47,.80,.80,.17,slab[3],bevel=.04)
    beam((x,south,-2.17),(wx+sign_x*.33,south,wz-.56),.156,wood[2],n=6)
    for h in [-2.28,wz-.76]:
        box(x,south,h,.415,.42,.092,metal)
    for u in [x,wx+sign_x*.72]:
        box(u,south,wz-.63,.124,.485,.772,metal,bevel=.014)
        for h in [-.49,-.09]:
            beam((u,south-.24,wz+h),(u,south-.283,wz+h),.053,gilt,n=6)
for i in range(6):
    box(7.90,south,-3.55+i*.395,.70,.76,.395,stone[i],bevel=.024)
box(7.90,south,wz-.805,.76,.82,.18,slab[1],bevel=.04)
# The rotating shaft passes through both bronze-lined housings.
part='Wheel'
beam((wx,north+.26,wz),(wx,south-.35,wz),.19,metal,n=16)
for yy in [wy-.55,wy+.52]:
    beam((wx,yy-.13,wz),(wx,yy+.13,wz),.36,timber[1],n=12)
    def wheel(i,r,off=0):
        a=i*pi/12
        return(wx+r*cos(a),yy+off,wz+r*sin(a))
    for i in range(24):
        for r in [2.17,1.94,.52]:
            beam(wheel(i,r),wheel(i+1,r),.113 if r!=.52 else .101,wood[3],n=5)
        if i%2==0:beam(wheel(i,.24),wheel(i,2.09),.099,timber[2],n=5)
        if yy<wy:
            beam(wheel(i,2.23),wheel(i,2.23,1.07),.176,pick(wood),n=5)
            beam(wheel(i,2.09,-.14),wheel(i,2.09,-.08),.071,gilt,n=6)
beam((wx,south-.32,wz),(wx,south-.395,wz),.238,bronze,n=12)
beam((wx,south-.395,wz),(wx,south-.467,wz),.159,metal,n=8)
beam((wx,south-.467,wz),(wx,south-.50,wz),.071,gilt,n=6)
part='08b / Mill garden'
light(6.64,-12.04,-.11,92,.72);light(4.68,-8.48,-.91,126,.8,(.21,.62,.97))
lamp(9.06,-9.79,.01,1.12,173);barrel(10.03,-9.83,.03);barrel(10.7,-9.68,.03);crate(13.63,-10.33,.03)
for x,y in [(9,-17),(9,-17.83),(9.79,-17.61),(17.1,-5.97),(17.81,-6.43),(-28.32,-11.67)]:barrel(x,y,.03)
border(14.83,-9.41,15.82,-6.94,.04,8,.5)
for x,y in [(12.65,-10.02),(14.26,-9.66),(15.84,-9.73),(15.21,-9.67),(13.91,-9.49)]:shrub(x,y,.35,.5,grass,26)
for i in range(130):
    x=R(wx-1.18,wx+1.18);y=R(wy-1.61,wy-.89)
    rock(x,y,-2.61,R(.066,.249),.083,R(.045,.24),pick(['A7E1DB','6CBABE','579FA4']),5)
# distant skyline behind the ravine, close woods and river mouth
part='09 / Hollow and embers'
for sg in [-1,1]:
    box(sg*36,0,-8,57,92,3.81,rocks[0])
    box(sg*46,11,-5,16,56,6.5,rocks[0])
    for i in range(68):
        x=sg*R(32,52);y=R(-31,37)
        rock(x,y,-5,3.9,4,R(5,10),pick(rocks),emit=y<=16.2);fir(x,y,R(0,4),R(7,19))
    for i in range(38):
        x=sg*R(8,36);y=R(-35,-25)
        fir(x,y,-4,R(6,11))
    for i in range(13):
        x=sg*R(5.2,7.5);y=R(-34,-23);rock(x,y,-4.76,1.7,1.71,R(2,5),pick(rocks))
    for i in range(20):
        y=R(-19,16)
        x=sg*R(6.85,7.79)
        if y>3 and y<9 or sg==1 and -12<y<-3:continue
        roof=0 if y<-3 else (2.4 if y<4 else 4.8)
        start=len(batches[part][0])
        shrub(x,y,R(-1.1,roof-.33),R(.57,1.23),cedar,43)
        clear_freight_deck(start)
for i in range(14):rock(R(-7,7),26.71,-3,2,2,R(4,8),pick(rocks))
flush()
# III / Cut ashlar, station metalwork, ridge details and plants at human scale.
# Keep these additions out of the original random stream.
rnd.seed(17541)
part='12 / Clockmakers arch'
ashlar=palette('827778 726971 81797B 8A7970 97877D 726674 88818A 817775 89868D',tex=True)
trim=palette('CCB69A B4A798 CEBDA9 A59384 B8A990 AD9F9B',tex=True)
copper=palette('836138 93653C A77443 F2CE8C B98E59')
for sg in (-1,1):
    x=7.27*sg
    for y in (3.92,8.08):
        for layer in range(13):
            z=4.825+.236*layer
            cut=R(-.1,.1)
            if y<6 and 4<=layer<12: continue
            for k in range(4):
                sn,cs=sin(k*pi/2),cos(k*pi/2)
                edges=[-.56,cut,.56] if layer%2==0 else [-.56,-.32+cut*.37,.27+cut*.44,.56]
                for lo,hi in zip(edges,edges[1:]):
                    u=(lo+hi)*.5
                    box(x+cs*.53-sn*u,y+sn*.53+cs*u,z,.12+R(-.01,.02),hi-lo-.011,.226,pick(ashlar),k*pi/2,.022)
            if layer in [2,11]:
                box(x,y,z,1.26,1.26,.09,pick(trim),bevel=.023)
                box(x,y,z+.081,1.205,1.205,.044,bronze)
        for i in (-1,1):
            for j in (-1,1):
                if y>6:
                    for k in (0,1,2,3,4):
                        box(x+i*.529,y+j*.529,5.53+.452*k,.167,.167,.435,pick(trim),bevel=.024)
                else:
                    # Open loggia. Thin iron mullions pass briefly in front of
                    # the sprite, leaving the actual path visible through them.
                    u=x+i*.474;v=y+j*.46
                    post(u,v,5.745,.074,1.922,patina[0],.068,8)
                    post(u,v,5.754,.098,.31,patina[2],.075,8)
                    for h,r in [(5.777,.104),(5.883,.08),(7.391,.085),(7.539,.112)]:
                        post(u,v,h,r,.056,copper[3],n=8)
                    beam((u,v,7.194),(u-i*.391,v,7.604),.031,bronze,n=6)
                    beam((u,v,7.194),(u,v-j*.391,7.604),.031,bronze,n=6)
                post(x+i*.49,y+j*.49,8.42,.057,.46,copper[4],.011,6)
        if y<6:
            box(x,y,5.733,1.265,1.25,.101,pick(trim),bevel=.023)
            box(x,y,5.692,1.267,1.25,.044,copper[1])
            box(x,y,7.554,1.244,1.23,.107,patina[0],bevel=.015)
            box(x,y,7.584,1.28,1.26,.044,copper[3])
        for j in (-1,1):
            if y<6:continue
            box(x+.607*j,y,5.73,.056,.42,1.49,patina[1])
            for dy in (-.195,.195):box(x+.641*j,y+dy,5.77,.03,.032,1.42,copper[3])
            for k in range(4):
                def jewel(i):
                    a=i*pi/2
                    return (x+.654*j,y+.149*cos(a),6.49+.47*sin(a))
                beam(jewel(k),jewel(k+1),.022,gold,n=5)
            beam((x+.67*j,y,6.49),(x+.71*j,y,6.49),.107,gilt,n=8)
        for k in range(8):
            a=k*pi/4
            box(x+.613*cos(a),y+.613*sin(a),8.079,.209,.16,.141,pick(trim),a,.021)
        # Side supports at the pier head, a lower dentil band, tile flashings.
        for k in range(5):
            for q in (-1,1):
                box(x+.609*q,y-.465+k*.232,7.775,.157,.132,.128,pick(trim),bevel=.018)
                box(x-.465+k*.232,y+.609*q,7.78,.132,.157,.128,pick(trim),bevel=.018)
        for k in [0,3,6]:post(x,y,8.356+.2*k,.928-.117*k,.04,pick(copper),n=4)
        for q in (-1,1):
            for k in range(3):
                box(x+q*.64,y-.43+k*.43,5.02,.08,.28,.18,pick(ashlar),bevel=.023)
    # A pier-to-pier fan of tapered voussoirs, with a keystone above the lane.
    for i in range(17):
        a=i*pi/17+.004;b=(i+1)*pi/17-.004
        def arc(t,r):
            return (6+(1.63+r)*cos(t),7.49+(1.29+r)*sin(t))
        f=.405 if i==8 else .324
        u=.31 if i==8 else .208
        pts=[(x+dx,Y,Z) for dx in (-u,u) for Y,Z in [arc(b,0),arc(a,0),arc(a,f),arc(b,f)]]
        geo(pts,[(3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)],pick(trim if i%2==0 else ashlar))
        for side in [1,-1]:
            beam((x+side*.221,*arc(a,.024)),(x+side*.221,*arc(b,.024)),.043,copper[1],n=5)
            beam((x+side*.224,*arc(a,.29)),(x+side*.224,*arc(b,.29)),.032,copper[3],n=5)
    for j in (-1,1):
        beam((x+j*.292,6,9.34),(x+j*.32,6,9.34),.354,gilt,n=32)
        beam((x+j*.321,6,9.34),(x+j*.335,6,9.34),.306,patina[0],n=24)
        for k in range(8):
            a=pi*k/4;u=.233 if k%2==0 else .141
            beam((x+j*.354,6,9.34),(x+j*.354,6+u*cos(a),9.34+u*sin(a)),.045,tiny,.004,5)
        beam((x+j*.35,6,9.34),(x+j*.39,6,9.34),.068,glass,n=8)
    for y in (3.92,8.08):
        for i in range(8):
            box(x,y,4.30-i*.69,1.27,1.32,.086,pick(ashlar),bevel=.018)
for y,d in ((3.92,-1),(8.08,1)):
    for j in range(10):
        x=-6.36+j*1.414
        box(x,y,4.448,1.363,.62,.154,pick(ashlar),bevel=.033)
        for i in (-1,1):
            box(x+i*.379,y+d*.242,4.31,.19,.32,.191,pick(trim),bevel=.021)
    for j in range(5):
        x=(j-2)*3.59
        box(x,y,5.32,.808,.846,.112,pick(trim),bevel=.017)
        for q in (-1,1):
            beam((x,y+.39*q,5.16),(x,y+.431*q,5.16),.168,copper[1],n=8)
            beam((x,y+.43*q,5.16),(x,y+.46*q,5.16),.115,patina[0],n=8)
            beam((x,y+.45*q,5.16),(x,y+.48*q,5.16),.069,copper[3],n=4)
    for j in range(37):
        a=j*pi/36
        xx=6.91*cos(a);zz=4.08-5.42+5.91*sin(a)
        beam((xx,y+d*.21,zz),(xx,y+d*.33,zz),.076,copper[1],n=6)
    for x in [-5.36,-1.81,1.81,5.36]:
        for i in range(3):
            box(x+(i-1)*.365,y-d*.223,4.985,.342,.07,.221,pick(ashlar),bevel=.012)
# Inlaid star: alternate satin brass and oxidised copper.
for x,y,z,r in [(-23,-12,.059,1.96),(21,5.12,4.856,1.18),(0,6,4.856,1.16)]:
    for i in range(32):
        a=i*tau/32; b=(i+1)*tau/32
        beam((x+r*.928*cos(a),y+r*.928*sin(a),z),(x+r*.928*cos(b),y+r*.928*sin(b),z),.012,copper[1],n=4)
        if i%4:
            p=r*(.845 if i%2==0 else .886)
            beam((x+p*cos(a),y+p*sin(a),z),(x+r*.91*cos(a),y+r*.91*sin(a),z),.014,copper[3],n=4)
    for i in range(8):
        a=i*tau/8
        u=r*(.62 if i%2 else 1)
        geo([(x,y,z),(x+.24*u*cos(a)+.13*r*sin(a),y+.24*u*sin(a)-.13*r*cos(a),z),(x+u*cos(a),y+u*sin(a),z)],[(0,1,2)],patina[1])
    post(x,y,z,.147*r,.012,copper[3],n=8)
    post(x,y,z+.012,.087*r,.01,patina[2],n=8)
part='13 / Details and steps'
for x,y,z,n,width in [(-14,-7,.02,12,3.3),(-10,0,2.42,12,3.3),(20,-7,.02,12,3.3),(14,0,2.42,12,3.3),(-19,8+2/3,4.82,16,2.9),(12,8+2/3,4.82,16,2.9)]:
    for j in range(n):
        for i in range(5):
            w=(width-.36)/5.
            u=x+(i-2)*w
            box(u,y+j/3-.013,z+j*.2,w-.008,.073,.154,pick(ashlar),bevel=.012)
            box(u,y+(j+.5)/3-.02,z+(j+1)*.2-.026,w-.009,.323,.02+R(-.002,.002),pick(trim),bevel=.009)
        if j in [2,5,8,11,14]:
            for q in (-1,1):
                post(x+q*width*.5,y+(j+.5)/3,z+(j+1)*.2+.379,.108,.027,copper[2],n=8)
    for sg in (-1,1):
        u=x+sg*width*.5
        for v,w in [(y,z),(y+n/3,z+n*.2)]:
            box(u,v,w+.32,.711,.711,.08,pick(trim),bevel=.018)
            box(u,v,w+.59,.745,.745,.051,pick(ashlar),bevel=.016)
            beam((u,v-.343,w+.49),(u,v-.366,w+.49),.078,copper[4],n=4)
# Fascia, stones, stills and a flower box under the town windows.
for x,y,z,w,d,n in [(-12.36,9.67,4.82,6.27,4.17,2),(11.29,-9.1,.03,5.76,4.53,1),(-23.23,-1.32,2.41,6.28,4.39,2),(24.88,-.84,2.42,6.11,4.25,1),(27.12,-10,.02,7.57,6.4,2),(30.1,6.28,4.81,5.59,5.71,3)]:
    h=z+n*2.69+.22
    for side in [-1,1]:
        for k in range(8):
            box(x+side*(w*.5-.123),y-.161,z+k*.256,.24+.14*(k%2),.149,.24,pick(ashlar),bevel=.018)
        for j in range(3):
            for k in range(3):
                box(x+side*w/3+(j-1)*.561,y-.091,z+.18+k*.157,.552,.161,.149,pick(ashlar),bevel=.012)
        u=x+side*w/3
        box(u,y-.31,z+.56,1.21,.34,.24,wood[1],bevel=.027)
        for a in (-.5,-.16,.16,.5):box(u+a,y-.493,z+.538,.049,.045,.31,timber[1])
        for j in range(18):
            xx=u+R(-.56,.56); yy=y+R(-.42,-.24)
            post(xx,yy,z+.78,.017,.15,pick(grass),n=4)
            rock(xx,yy,z+R(.793,.91),.062,.055,.089,pick(flowers),4)
        for i in range(12):
            xx=x+side*(i+.5)*w*.045
            zz=h+.39*w*(1-.09*(i+.5))+.12
            beam((xx,y-.538,zz),(xx,y-.581,zz),.057,pick(copper),n=5)
        beam((x+side*w*.535,y-.22,h-.24),(x+side*w*.535,y+d+.21,h-.24),.104,patina[0],n=6)
    for i in range(12):
        post(x+w*.29,y+d*.63,h+.39*w*.35+i*.144,.484,.136,pick(ashlar),n=4)
    for j in range(3):
        beam((x+(-.37+j*.37),y-.336,z+.19),(x+(-.37+j*.37),y-.336,z+.34),.024,copper[3],n=4)
    # Cast bracket with a projecting hanging shop sign.
    u=x-1.11
    beam((u,y,z+2.47),(u,y-1.16,z+2.47),.054,metal,n=6)
    beam((u,y-.16,z+2.17),(u,y-.63,z+2.47),.041,metal,n=6)
    for j in [-1,1]:post(u,y-.826+j*.186,z+2.18,.023,.291,bronze)
    beam((u-.05,y-.826,z+1.934),(u+.05,y-.826,z+1.934),.333,bronze,n=12)
    for q in [-1,1]:
        beam((u+q*.051,y-.826,z+1.934),(u+q*.069,y-.826,z+1.934),.278,patina[1],n=12)
        beam((u+q*.069,y-.826,z+1.934),(u+q*.092,y-.826,z+1.934),.164,gold,n=4)
# The central eight bays rise into a segmental vault. Sample its section
# once for the folded sheets, front fascia and raised standing seams.
def canopy_height(i):
    return 7.92+.89*max(0,1-((i-9)/4)**2)

def canopy_panel(i,y,depth,offset,height,material):
    section=[(17.405+j*.4,canopy_height(j)+offset) for j in (i,i+1)]
    geo([(u,v,h+lift) for lift in (0,height) for (u,h),v in
         [(section[0],y),(section[1],y),(section[1],y+depth),(section[0],y+depth)]],faces,material)

for x in (17.87,24.13):
    for k in range(3):box(x,8.255,4.855+.128*k,.448-.052*k,.45-.046*k,.121,pick(trim),bevel=.014)
    post(x,8.255,5.21,.085,2.71,patina[0],n=8)
    for z in (5.21,5.38,7.55,7.76):post(x,8.255,z,.157,.071,copper[2],n=8)
    for q in (-1,1):
        beam((x,8.255,7.26),(x+.58*q,8.255,7.91),.039,copper[2],n=5)
for i in range(18):
    canopy_panel(i,7.9,1.26,0,.096,pick(patina))
    canopy_panel(i,7.86,.104,-.098,.118,pick(copper))
# These plants leave the centre of the route free. Small broken highlights
# around the bases give the character and steps a consistent scale.
part='14 / Ferns and meadow'
for x1,y1,x2,y2,z,n in [
 (-9.54,-10.1,-8.29,-4.1,.021,260),(-16.4,-6.83,-15.97,-3.33,.021,164),
 (-12.07,-3.54,-9.63,-3.25,.021,98),(-24.23,-17.91,-10.42,-17.21,.022,220),
 (-18.17,.21,-12.1,3.16,2.426,206),(-8.31,-2.59,-8.13,-.7,2.426,51),
 (8.2,-8.4,8.46,-4.2,.02,98),(11.27,-10.01,15.75,-9.43,.022,146),
 (8.56,8.61,10.03,12.88,4.826,140),(-8.89,8.53,-8.28,12.77,4.826,164),
 (-16.39,9.06,-13.77,9.32,4.826,74),(9.32,1.58,11.48,3.3,2.42,101),
 (17.41,.28,20.05,3.23,2.423,153),(25.98,5.03,26.79,7.17,4.822,86),
 (-19.8,19.26, -8.76,19.78,8.021,186),(8.6,19.26,19.21,19.78,8.021,168)]:
    for i in range(n):
        x=R(x1,x2);y=R(y1,y2);h=R(.082,.346)
        a=R(0,6.28)
        for k in range(4):
            f=a+1.58*k;dx=.048*cos(f);dy=.048*sin(f)
            u=x+dx;v=y+dy;w=h*R(.45,1.17)
            geo([(u+dy*.5,v-dx*.5,z),(u-dy*.5,v+dx*.5,z),(u+dx*h*6,v+dy*h*6,z+w)],[(0,1,2)],pick(grass+cedar[3:]))
        if i%12==0:
            post(x,y,z,.012,h+.129,grass[3],n=4)
            for j in range(3):
                rock(x,y,z+h+.04*j,.043-.006*j,.043-.006*j,.038,pick(flowers[3:]),4)
        if i%7==0:rock(x,y,z-.033,.1,.086,R(.074,.146),pick(rocks),5)
# Small shelves of ivy under the copings, not scattered randomly over paths.
for x,y,z,r in [(-12.46,3.58,5.20,1.27),(-18.41,3.48,5.16,1.77),(-17.03,-3.44,2.72,1.67),(17.88,3.53,5.14,1.75),(12,3.59,5.22,1.06),(10.5,-3.42,2.78,1.83),(-5.81,3.58,4.78,1.77),(6.32,3.55,4.6,2.66)]:
    vine(x,y,z,r)
flush()
# Infill that stands proud of the supplied facades; the source GLBs remain intact.
part='15 / Bakery and station'
sienna=palette('8A372B 9C4731 97442D A34627 BF5B3E 9D332B B7432D BB5336',tex=True)
x=-23.47;y=-7.11
for i in range(10):box(x+(i-4.5)*.151,y,.054,.141,.147,2.263,pick(wood),bevel=.013)
for z in [.13,1.17,2.19]:
    box(x,y-.086,z,1.51,.081,.096,timber[1],bevel=.007)
for dx in [-.792,.792]:
    post(x+dx,y-.129,.091,.093,2.32,timber[2],n=8)
    for z in [.14,2.211]:post(x+dx,y-.129,z,.133,.113,pick(trim),n=8)
for dx in [-.362,.362]:
    box(x+dx,y-.09,1.352,.597,.039,.654,patina[0])
    for i in range(3):
        for j in range(3):
            box(x+dx+(i-1)*.183,y-.119,1.385+j*.203,.15,.035,.169,pane[2 if j<2 else 1])
    beam((x+dx*.44,y-.18,1.056),(x+dx*.44,y-.244,1.056),.046,copper[3],n=8)
for i in range(2):
    box(x,y-.19-i*.284,.026,2.04-i*.14,.58,.173-i*.071,pick(trim),bevel=.027)
for side in [-1,1]:
    u=x+side*1.981
    for j in range(3):
        for i in range(4):
            box(u+.49*(i-1.5),-6.735,j*.17+.04,.484,.227,.164,pick(ashlar),bevel=.014)
    box(u,-6.855,.503,1.766,.338,.114,trim[1],bevel=.023)
    box(u,-6.824,2.149,1.76,.268,.125,timber[0],bevel=.028)
    for dx in [-.881,.881]:
        box(u+dx,-6.775,.53,.096,.165,1.7,wood[0])
    for i in range(26):
        dx=R(-.71,.71)
        rock(u+dx,-6.971,.599,.082,.093,R(.06,.164),pick(cedar),5)
        if i%2==0:rock(u+dx,-6.975,.687,.062,.077,R(.053,.12),pick(flowers),5)
    box(u,-6.93,2.59,2.32,.142,.118,timber[0],bevel=.018)
# Follow the measured cross-section of the barrel vault. The dormer breaks
# the rows below the ridge. The source tiles still show in the joints.
vault=[(-6.908,2.64),(-6.568,3.496),(-6.218,4.269),(-5.708,4.896),(-5.07,5.356),(-4.497,5.521)]
for n,(a,b) in enumerate(zip(vault,vault[1:])):
    dy=b[0]-a[0];dh=b[1]-a[1]
    for k in range(3):
        for j in range(26):
            u=-26.726+.1255+j*.251
            if abs(u+23.47)<.724 and n<3: continue
            v=a[0]+dy*k/3;h=a[1]+dh*k/3
            geo([(u+q,v+dy*t/3-w*.031,h+dh*t/3+w*.033) for q in (-.122,.122)
                for t,w in [(0.,1.85),(1.03,.69),(1.,0.),(0.,0.)]],[(0,4,5,1),(0,1,2,3),(0,3,7,4),(4,7,6,5)],pick(sienna))
    for u in (-26.71,-20.23):
        beam((u,a[0]-.056,a[1]+.024),(u,b[0]-.056,b[1]+.024),.065,wood[0],n=6)
for u in [-23.937,-23.002]:
    box(u,-7.279,3.27,.07,.114,.98,timber[2])
box(x,-7.296,3.245,1.19,.362,.136,trim[1],bevel=.034)
for i in range(4):box(x+(i-1.5)*.255,-7.434,3.367,.225,.118,.069,pick(wood),bevel=.012)
# Station: brass-ribbed canopy, mullioned panels, laid stone & a star crest.
for i in range(19):
    u=17.405+i*.4
    spring=canopy_height(i)
    box(u,8.54,spring+.092,.049,1.388,.056,copper[4],bevel=.011)
    if i%3==0:post(u,7.884,spring-.161,.047,.276,copper[3],n=7)
for i in range(5):
    w=3.8
    for j in range(7):
        box(21+(j-3)*w/7,8.143+i*.181,4.811+i*.156,w/7-.009,.204,.153,pick(trim),bevel=.016)
    box(21,8.035+i*.181,4.937+i*.156,w,.026,.036,copper[0])
for side in [-1,1]:
    u=21.+side*1.47
    post(u,9.02,5.59,.143,2.21,patina[1],n=10)
    for k in range(9):
        post(u,9.02,5.651+.26*k,.177,.026,copper[3],n=10)
    for i in range(2):
        xx=21.+side*(3.1+i*.973)
        box(xx,10.515,5.11,.812,.18,2.766,patina[0],bevel=.05)
        for j in range(2):
            for k in range(5):
                box(xx+.345*(j-.5),10.41,5.316+k*.48,.296,.078,.429,pane[pick([0,2,2,3])])
        for dx in [-.408,.408]:box(xx+dx,10.342,5.141,.061,.054,2.77,copper[1])
        box(xx,10.399,5.03,.923,.444,.181,trim[3],bevel=.03)
        box(xx,10.424,7.851,.976,.353,.112,copper[4],bevel=.025)
# Contour of the station clock doubles as a readout for the time cycle.
for i in range(24):
    a=i*tau/24
    beam((17.35+.559*cos(a),7.34,7.889+.559*sin(a)),(17.35+.559*cos(a),7.306,7.889+.559*sin(a)),.022,copper[3],n=6)
for u in [-1,1]:
    beam((17.35,7.567,6.911),(17.35+.43*u,7.567,7.474),.052,patina[0])
crest_z=canopy_height(9)-.24
beam((21,7.898,crest_z),(21,7.716,crest_z),.392,bronze,n=24)
beam((21,7.712,crest_z),(21,7.676,crest_z),.335,patina[1],n=24)
for i in range(8):
    a=i*pi/4;r=.273 if i%2==0 else .168
    beam((21,7.66,crest_z),(21+r*cos(a),7.66,crest_z+r*sin(a)),.059,tiny,.003,6)
flush()
# A second river bank behind the railway. Retain a view down the centre
# channel and gaps between the crowns, and never grow a branch over a track.
part='16 / Rail garden'
garden_seed=rnd.getstate()
rnd.seed(317561)
for sg in (-1,1):
    box(sg*28.4,31.25,-3.5,48.,9.1,9.65,rocks[2])
    box(sg*28.4,31.25,6.10,48.,9.1,.25,moss[1])
    for i in range(32):
        u=sg*(4.95+i*1.31)
        rock(u,27.55,4.82,.84,.71,1.62,pick(rocks))
        if i%4!=1:shrub(u,28.15,6.66,R(.52,.89),pick([cedar,leaves]),24)
    for i in range(21):
        u=sg*R(5.,45.8)
        v=R(28.4,33.7)
        rock(u,v,6.23,R(.22,.46),R(.24,.58),R(.18,.41),pick(rocks))
    for i in range(8):
        u=sg*R(5.1,45.6)
        shrub(u,32.68,6.85,R(.65,1.28),leaves,31)
# Same nine crowns, forked branches and individually modelled leaf clusters
# as the trees at the station. Stagger the silhouettes like the street oaks.
rail_trees=[
    (-42.1,30.9,6.6,cedar),(-36.2,30.0,5.5,leaves),(-30.6,31.4,7.1,cedar),
    (-24.4,30.6,6.5,cedar),(-18.3,31.2,5.6,cedar),(-12.5,30.4,6.6,leaves),
    (-6.4,31.0,6.32,maple),(5.9,30.3,6.65,cedar),(11.6,31.3,5.94,leaves),
    (18.2,30.7,7.25,cedar),(24.3,31.0,5.6,maple),(29.8,30.3,6.7,leaves),
    (36.3,31.1,7.3,cedar),(42.4,30.2,5.8,leaves)]
for i,(x,y,h,palette_rail) in enumerate(rail_trees):
    part='Grove%02d / Trackside oak'%i
    oak(x,y,6.29,h,palette_rail,.81)
    verts=batches[part][0]
    assert min(v[1] for v in verts)>26.65 and max(v[1] for v in verts)<35.1, (i,'rail tree envelope')
part='16 / Rail garden'
# Loose ground cover and dwarf shrubs by the tree roots. The lower terrace
# lets the crowns read above the parapet from a pedestrian's eye level.
for sg in (-1,1):
    for j in range(15):
        u=sg*(5.42+2.83*j)
        shrub(u,R(28.65,29.18),6.79,R(.65,.91),pick([leaves,cedar]),57)
    for j in range(9):
        u=sg*(5.8+4.5*j)
        shrub(u,33.22,6.95,R(.84,1.21),pick([cedar,leaves]),82)
    # A stone spur closes the outer end of the bank well behind the train.
    for j in range(5):
        rock(sg*(47.5+j*2.8),31.3,4.3,3.16,3.0,7.4+j*.88,pick(rocks),9)
rnd.setstate(garden_seed)
flush()
# Street-level relief. Work after the garden, with its own seed, so the
# original trees, lights, steps and moving parts keep their placements.
rnd.seed(93047)
part='Arcade / Station entrance'

def fanlight(x,y,z,w,h,frame):
    # A half ellipse with individually glazed lights, leading and an archivolt.
    def point(i,scale=1,forward=0):
        return (x+w*scale*cos(i*pi/12),y-forward,z+h*scale*sin(i*pi/12))
    for i in range(12):
        geo([(x,y,z),point(i),point(i+1)],[(0,1,2)],pane[2 if i%3 else 3])
        beam(point(i,1,.03),point(i+1,1,.03),.061,frame,n=6)
        beam(point(i,.92,.057),point(i+1,.92,.057),.018,copper[3],n=5)
        if i%2==0:
            beam((x,y-.026,z),point(i,1,.026),.025,frame,n=5)
    box(x,y-.031,z-.04,w*2+.12,.094,.09,frame,bevel=.012)
    beam((x,y-.05,z),(x,y-.1,z),.093,gilt,n=8)

def station_entry():
    # Open webs beneath the rolled edge of the vault, converging on the star.
    for i in range(18):
        def lip(j,dz):return (17.405+j*.4,7.833,canopy_height(j)+dz)
        beam(lip(i,.042),lip(i+1,.042),.036,copper[3],n=6)
        beam(lip(i,-.19),lip(i+1,-.19),.042,patina[2],n=6)
        if 5<=i<13:
            beam(lip(i,-.18),(17.605+i*.4,7.833,7.731),.029,bronze,n=5)
            beam(lip(i+1,-.18),(17.605+i*.4,7.833,7.731),.029,bronze,n=5)
    box(21,7.861,7.683,7.28,.141,.08,patina[1],bevel=.015)
    box(21,7.778,7.691,7.29,.032,.033,gilt)
    # Recessed door, glazed transom, two inset panels and bronze pulls.
    box(21,10.138,5.583,2.16,.2,2.58,coal)
    fanlight(21,9.965,7.47,1.009,.578,patina[0])
    for side in (-1,1):
        u=21+.482*side
        box(u,9.987,5.594,.934,.103,1.851,patina[0],bevel=.019)
        for dx in [-.393,.393]:
            box(u+dx,9.923,5.62,.043,.046,1.783,copper[2])
        for k in range(3):
            box(u,9.911,5.65+k*.165,.668,.081,.147,wood[0],bevel=.02)
        for k in range(2):
            for j in range(3):
                box(u+(k-.5)*.35,9.913,6.31+.353*j,.296,.058,.293,pane[(j+k)%3])
        box(u,9.873,6.159,.791,.074,.066,gilt,bevel=.012)
        post(21+.113*side,9.815,6.047,.032,.345,gold)
        for h in (6.06,6.38):
            beam((21+.113*side,9.823,h),(21+.113*side,9.94,h),.04,bronze,n=6)
        # A dressed stone return on both sides and a stepped column foot.
        u=21+side*1.178
        for j in range(9):
            box(u,10.075,5.595+j*.267,.343,.481,.258,pick(trim),bevel=.018)
        for u,y in [(21+side*1.47,9.02),(21+side*3.13,8.255)]:
            for h,r,finish in [(7.41,.172,copper[1]),(7.53,.214,gilt),(7.627,.25,patina[2])]:
                post(u,y,h,r,.1,finish,n=10)
        for j in range(3):
            post(21+side*1.47,9.02,5.58+j*.153,.274-.036*j,.15,pick(trim),n=8)
        u=21+side*1.688
        box(u,8.225,4.957,.305,.307,.547,ashlar[3],bevel=.038)
        box(u,8.225,5.484,.373,.373,.111,trim[2],bevel=.028)
        beam((u,8.225,5.557),(u,9.025,6.231),.078,bronze,n=6)
        beam((u,9.025,6.231),(21+side*1.47,9.025,6.231),.078,bronze,n=6)
        # The wings have paired brick piers and segmental window heads.
        for j in range(2):
            u=21+side*(3.1+j*.973)
            for k in range(7):
                a=pi*k/7;b=pi*(k+1)/7
                geo([(u+(.415+r)*cos(t),v,7.94+(.238+r)*sin(t)) for v in (10.23,10.54)
                     for t,r in [(b,0),(a,0),(a,.155),(b,.155)]],faces,pick(trim))
        for j in range(11):
            box(21+side*4.724,10.487,4.84+j*.329,.39+.086*(j%2),.375,.32,pick(ashlar),bevel=.028)
        # Fluted upper piers and a rail catching light above the canopy.
        u=21+side*1.482
        for dx in (-.105,0,.105):post(u+dx,9.074,8.125,.049,1.476,trim[1],n=6)
        for h in (8.123,9.493):box(u,9.219,h,.62,.56,.154,trim[2],bevel=.03)
        for h in (8.489,9.02):
            beam((21,8.835,h),(u,9.288,h),.062,copper[4],n=6)
            beam((u,9.288,h),(21+side*4.58,10.016,h),.061,copper[4],n=6)
        box(21+side*3.031,9.68,8.371,3.233,.216,.136,patina[0],side*.23,.021)
        for j in range(5):
            q=(j+.5)/5
            box(u+side*3.098*q,9.288+.728*q,8.219,.18,.214,.174,trim[j],bevel=.019)
            beam((u+side*3.098*q,9.288+.728*q,8.283),
                 (u+side*3.098*q,10.555,8.283),.076,timber[0],n=4)
        for j in range(7):
            q=(j+.5)/7
            post(u+side*3.098*q,9.288+.728*q,8.489,.033,.531,patina[1],n=5)
            post(u+side*3.098*q,9.288+.728*q,8.694,.074,.117,gilt,n=4)
    box(21,9.419,5.601,1.47,1.047,.033,'852741')
    for side in (-1,1):box(21+side*.657,9.419,5.634,.038,1.047,.008,copper[3])

station_entry()
part='Bakehouse / Market windows'

def bakery_front(x):
    # Recesses, glazed cabinets and narrow striped drip edges. All the
    # stiles are outside the two animated doors and their hinge sweep.
    for side in (-1,1):
        u=x+side*1.981
        box(u,-6.639,.612,1.677,.119,1.553,timber[1])
        for i in range(4):
            for j in range(3):
                box(u+(i-1.5)*.408,-6.719,.69+j*.478,.361,.05,.415,pane[(i+j*2)%3])
        for i in range(5):
            box(u+(i-2)*.407,-6.783,.617,.055,.104,1.542,wood[0],bevel=.008)
        for j in range(3):
            box(u,-6.788,.605+.484*j,1.682,.123,.073,timber[2])
        for j in range(9):
            xx=u+(j-4)*.219
            geo([(xx+dx,v,h+lift) for lift in (0,.073) for dx,v,h in
                 [(-.109,-7.288,2.238),(.109,-7.288,2.238),(.109,-6.77,2.567),(-.109,-6.77,2.567)]],faces,pick(shingles[2]))
            box(xx,-7.294,2.115,.215,.068,.146,patina[2],bevel=.013)
            beam((xx,-7.323,2.12),(xx,-7.354,2.12),.033,copper[3],n=6)
        box(u,-7.335,2.225,2.013,.049,.047,gilt)
        for dx in [-.856,.856]:
            beam((u+dx,-6.831,1.867),(u+dx,-7.242,2.244),.044,wood[1],n=5)
        # Drainpipes bend round the outer ends of the eaves.
        v=x+side*3.136
        post(v,-6.854,.227,.062,2.363,patina[1],n=7)
        for h in (.32,1.45,2.417):post(v,-6.854,h,.086,.076,copper[4],n=7)
        beam((v,-6.854,.262),(v,-7.059,.095),.067,patina[2])
        box(u,-6.975,2.59,2.45,.152,.102,copper[1],bevel=.023)
        for j in range(6):
            box(u+(j-2.5)*.372,-7.057,2.424,.143,.17,.169,pick(wood),bevel=.019)
    # A hanging loaf on the gabled wing, clear of the door close-up.
    u=x-4.044
    for i in range(7):
        box(u,-5.956,.122+.274*i,1.42,.162,.264,pick(plaster),bevel=.015)
    for dx in [-.676,.676]:
        box(u+dx,-6.05,.127,.131,.159,2.391,timber[0])
        beam((u+dx,-6.128,1.871),(u+dx*.48,-6.128,2.327),.061,wood[0],n=5)
    box(u,-6.143,2.336,1.648,.244,.143,timber[2],bevel=.027)
    for dx in [-.321,.321]:post(u+dx,-6.192,1.891,.031,.481,bronze,n=5)
    box(u,-6.182,1.183,1.107,.139,.794,copper[4],bevel=.047)
    box(u,-6.263,1.237,1.016,.066,.678,patina[0],bevel=.025)
    for i in range(5):
        dx=(i-2)*.149
        beam((u+dx-.061,-6.321,1.481),(u+dx+.064,-6.321,1.643),
             .115-.023*abs(i-2),gold,.139-.019*abs(i-2),7)
    # Copper flashing over the dormer and a recessed, glowing fan.
    fanlight(x,-7.344,4.11,.526,.422,timber[2])
    for i in range(12):
        def lip(t):return (x+.724*cos(t*pi/12),-7.423,4.18+.696*sin(t*pi/12))
        beam(lip(i),lip(i+1),.041,copper[4],n=6)
    for j in range(5):
        box(x+(j-2)*.211,-7.47,3.358,.207,.179,.197,wood[j],bevel=.014)
    for j in range(24):
        u=x+R(-.473,.473)
        h=R(3.536,3.644)
        rock(u,-7.482,h-.046,.091,.085,.102,pick(cedar),5)
        if j%2:rock(u,-7.542,h+.018,.059,.056,.075,pick(flowers),5)
    # Alternating fired-clay ridge caps, end disks and a flue above the oven.
    for i in range(19):
        u=x+(i-9)*.345
        beam((u-.17,-4.49,5.528),(u+.17,-4.49,5.528),.142,pick(sienna),.119,8)
    u=x-2.28
    for j in range(7):
        for side in (-1,1):
            box(u+(.18*side if j%2 else 0),-4.94+(.146*side if not j%2 else 0),5.01+j*.156,
                .35 if j%2 else .72,.586 if j%2 else .284,.149,pick(sienna),bevel=.015)
    box(u,-4.94,6.086,.858,.714,.136,trim[1],bevel=.037)
    for side in (-1,1):
        post(u+.184*side,-4.94,6.222,.129,.271,wood[2],.103,8)
        post(u+.184*side,-4.94,6.46,.148,.079,sienna[0],n=8)
        post(u+.184*side,-4.94,6.538,.094,.008,coal,n=8)

bakery_front(-23.47)
part='Joinery / Street fronts'

def dress_house(x,y,z,w,d,n,pal):
    # Two side windows per floor were flush with the plaster. Give each
    # opening a reveal, a drip hood, a projecting sill and a timber brace.
    h=z+n*2.69+.22
    for side in (-1,1):
        u=x+side*w*.5
        for level in range(n):
            base=z+level*2.69
            box(u,y+d*.52,base+.16,.17,.142,2.55,timber[0])
            for v in (y+d*.29,y+d*.75):
                for sg in (-1,1):
                    box(u+side*.04,v+sg*.492,base+.867,.142,.106,1.264,timber[2])
                    beam((u+side*.06,v,base+.201),(u+side*.06,v+sg*.61,base+.827),.062,timber[0],n=4)
                box(u+side*.079,v,base+.774,.382,1.263,.126,pick(trim),bevel=.024)
                box(u+side*.062,v,base+2.061,.228,1.184,.121,timber[0],bevel=.018)
                box(u+side*.098,v,base+2.181,.331,1.266,.065,shingles[pal][3],bevel=.018)
                box(u+side*.045,v,base+1.84,.061,.946,.048,wood[0])
        box(u+side*.035,y+.247,h-.452,.215,.436,.162,timber[0],bevel=.021)
        for i in range(7):
            box(u+side*.026,y+.134,z+.186+i*.224,.247,.332+.17*(i%2),.216,pick(ashlar),bevel=.017)
        # Carved barge board and projecting rafter tails on the gable.
        beam((x,y-.505,h+.39*w-.128),(x+side*.55*w,y-.505,h-.039*w-.128),.057,wood[1],n=5)
        for i in range(6):
            ratio=(i+.5)/6
            box(x+side*.55*w*ratio,y-.265,h+w*.39*(1-1.1*ratio)-.175,.132,.467,.145,timber[2],bevel=.019)
    # Segmented ridge and paired chimney pots break up the roof silhouette.
    count=ceil((d+.84)/.48)
    for i in range(count):
        v=y-.42+i*(d+.84)/count
        beam((x,v,h+.39*w+.119),(x,v+(d+.84)/count,h+.39*w+.119),.153,pick(shingles[pal]),.129,7)
    u=x+w*.29;v=y+d*.63
    top=h+.39*w*1.03+.18
    box(u,v,top-.287,.803,.803,.074,copper[1],bevel=.018)
    for side in (-1,1):
        post(u+side*.192,v,top,.139,.31,sienna[1],.123,7)
        post(u+side*.192,v,top+.262,.165,.093,sienna[3],n=7)
        post(u+side*.192,v,top+.355,.119,.008,coal,n=7)

    # Projecting iron balconies only on the upper storeys facing the road.
    if n<2 or w<5.3:return
    base=z+2.69
    box(x,y-.372,base+.048,2.169,.749,.138,timber[1],bevel=.029)
    for i in range(9):
        box(x+(i-4)*.231,y-.418,base+.186,.225,.706,.061,pick(wood))
        post(x+(i-4)*.231,y-.737,base+.24,.026,.549,patina[0],n=5)
    for side in (-1,1):
        u=x+side*.94
        beam((u,y-.05,base-.462),(u,y-.64,base+.06),.066,timber[2],n=5)
        post(u,y-.737,base+.184,.047,.668,metal,n=6)
        post(u,y-.737,base+.839,.071,.102,copper[3],.006,6)
        beam((u,y-.742,base+.782),(u,y-.084,base+.782),.039,copper[1],n=5)
    for dz in (.325,.786):box(x,y-.737,base+dz,1.927,.074,.052,copper[4],bevel=.013)
    for i in range(4):
        u=x+(i-1.5)*.462
        for sign in (-1,1):
            beam((u,y-.756,base+.336),(u+sign*.198,y-.756,base+.558),.022,gilt,n=4)
            beam((u,y-.756,base+.775),(u+sign*.198,y-.756,base+.558),.022,gilt,n=4)

for data in street_fronts:dress_house(*data)

# Detail the two stone faces below the balustrade of the west shop.
for h in (7.27,9.007,11.037):
    for i in range(12):
        box(-28.919+(i+.5)*.45,6.819,h,.439,.353,.144,pick(trim),bevel=.023)
        box(-28.919+(i+.5)*.45,6.814,h-.124,.19,.271,.142,pick(ashlar),bevel=.017)
for u in (-28.718,-23.714):
    for i in range(18):
        box(u,6.938,4.876+.336*i,.34+.123*(i%2),.319,.326,pick(ashlar),bevel=.022)

part='Parapets / Lamp bridge'
for y,sign in [(3.92,-1),(8.08,1)]:
    # Short chamfered steps in the coping, with a shadow gap below each
    # overhang. Keep the inner rail and the traveller's sightline clear.
    for j in range(-2,2):
        u=(j+.5)*3.59
        for i in range(4):
            v=u+(i-1.5)*.684
            box(v,y,5.493,.671,.638,.103,pick(trim),bevel=.023)
            box(v,y+sign*.249,5.273,.658,.094,.074,pick(ashlar),bevel=.016)
        box(u,y,5.567,.719,.717,.092,slab[0],bevel=.021)
        box(u,y+sign*.274,4.833,.368,.224,.648,pick(ashlar),bevel=.031)
        box(u,y+sign*.29,5.365,.49,.246,.108,pick(trim),bevel=.018)
        beam((u,y+sign*.392,5.139),(u,y+sign*.425,5.139),.122,patina[1],n=8)
        beam((u,y+sign*.426,5.139),(u,y+sign*.459,5.139),.074,gilt,n=4)
    for j in (-1,1):
        x=7.27*j
        # Seat the flashings along the diagonal hips of the four-sided posts.
        for k in range(4):
            a=pi*k/2+pi/4
            beam((x+.906*cos(a),y+.906*sin(a),8.37),
                 (x+.073*cos(a),y+.073*sin(a),9.752),.031,copper[4],.016,5)
        post(x,y,9.71,.117,.083,copper[4],n=8)
        post(x,y,9.795,.012,.134,gilt,.103,6)
        post(x,y,9.929,.103,.195,copper[3],.007,6)
        if sign>0:
            for k in range(5):
                box(x,y-.594,5.531+k*.406,.619,.126,.395,pick(ashlar),bevel=.029)
flush()
# The portable lantern is attached to a bone-free socket on the player's sprite.
part='Lantern'
post(0,0,-.148,.134,.053,bronze,n=6)
post(0,0,-.094,.105,.219,glass,n=6)
post(0,0,.124,.139,.074,metal,.062,6)
post(0,0,.19,.018,.102,bronze,n=6)
for i in range(4):post(.103*cos(i*pi/2),.103*sin(i*pi/2),-.092,.011,.221,metal)
flush()
for name,x,y,z in firelist:
    ob=bpy.data.objects[name];ob.data.transform(Matrix.Translation((-x,-y,-z)));ob.location=x,y,z
    ob['brazier_scale']=fire_scales[name]
ob=bpy.data.objects['Wheel']
ob.location=(wx,wy,wz);ob.data.transform(Matrix.Translation(-ob.location))
bpy.context.view_layer.update()
# Source for further set dressing. The dynamic actors and FX live in Godot.
bpy.ops.object.camera_add(location=(3,-87,58))
cam=bpy.context.object
cam.rotation_euler=(Vector((0,0,4.36))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.lens=43;s.camera=cam
s.render.resolution_x=1920;s.render.resolution_y=1080
bpy.ops.object.light_add(type='SUN',rotation=tuple(map(radians,(-36,30,-14))))
sun=bpy.context.object;sun.data.color=(.45,.62,1);sun.data.energy=2.45
s.world=bpy.data.worlds.new('Evening');s.world.color=(.085,.080,.2)
for area in bpy.context.screen.areas:
    if area.type=='VIEW_3D':
        v=area.spaces.active;v.region_3d.view_perspective='CAMERA';v.shading.color_type='MATERIAL';v.overlay.show_overlays=False
bpy.ops.object.select_all(action='DESELECT')
bpy.ops.file.pack_all()
s['starbrook_lights']=json.dumps(lights+[[21,6.09,-5.91,24,.58,1,.415,.121]])
s['starbrook_fires']=json.dumps(firelist)
for i,(h,e,rough,tex) in enumerate(mats):
    m=mats[h,e,rough,tex]
    m['paint']=h
    m['strength']=e
    m['family']=next((name for name,col in [
        ('brick',stone+ashlar),('cap',slab+trim),('road',pave),
        ('rock',rocks),('turf',moss),('timber',wood+timber),('roof',sum(shingles,[])+sienna),
        ('leaf',leaves+cedar+pine+maple),('grass',grass+flowers+autumn),('lime',plaster+[ivory]),
        ('metal',copper+patina+[gilt,coal,mat(metal),mat(cap),mat(bronze),mat(gold)]),
        ('window',pane[:4]),('cool',pane[4:]),('spark',[spark,tiny,blueglow]),
        ('fire',[heart,glass,core,flame])] if m in col), 'warm' if e>.5 else 'paint')
bpy.ops.wm.save_as_mainfile(filepath=str(work/'Starbrook-Rail.blend'),compress=True)
print('Baked scenery',len(lights),'lights',len(firelist),'fires')
