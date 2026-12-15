"""Build a compact corner stream directly from the evaluated Blender meshes.
Preserves flat edges, source texture UVs and separate movable pieces. The stream
is an intermediate, read once by Godot's pack_set.gd. No Python in the game.
"""
from pathlib import Path
import hashlib,math,os,json,struct,bpy,numpy as np
from bpy_extras.object_utils import world_to_camera_view
from mathutils import Vector
s=bpy.context.scene
stage=Path(os.environ.get('STAGE',Path.cwd()/'data')).resolve()
stage.mkdir(parents=True,exist_ok=True)
texout=stage/'houses';texout.mkdir(exist_ok=True)
families='paint brick cap road rock turf timber roof leaf grass lime metal window cool spark fire warm'.split()
meta=dict(groups=[],lights=json.loads(s['starbrook_lights']),fires=json.loads(s['starbrook_fires']),families=families)
def arr(group,field,dtype,n=1):
    a=np.empty(len(group)*n,dtype=dtype)
    group.foreach_get(field,a)
    return a.reshape(-1,n) if n>1 else a
def coord(v):
    return np.stack([v[:,0],v[:,2],-v[:,1]],axis=1).astype('<f4')
def loc(v):return [round(x,5) for x in (v[0],v[2],-v[1])]

# A camera's own axes are +X right, +Y up and -Z forward in both engines.
# Only its world-space columns and position need the change of basis.
def world(v):
    return [v.x,v.z,-v.y]

def source_setup(scene):
    cam=scene.camera
    if cam.data.type!='PERSP' or cam.data.shift_x or cam.data.shift_y:
        raise ValueError("Starbrook needs an unshifted perspective camera")
    frame=cam.data.view_frame(scene=scene)[0]
    transform=cam.matrix_world.normalized()
    sun=next(o for o in scene.objects if o.type=='LIGHT' and o.data.type=='SUN' and not o.hide_render)
    bg=next(n for n in scene.world.node_tree.nodes if n.type=='BACKGROUND')
    ambient=[v*bg.inputs['Strength'].default_value for v in bg.inputs['Color'].default_value[:3]]
    lamps=[]
    for o in scene.objects:
        if o.type!='LIGHT' or o.data.type!='POINT' or o.hide_render:continue
        d=o.data
        lamps.append([*world(o.matrix_world.translation),d.energy,d.shadow_soft_size,*d.color])
    path=Path(bpy.data.filepath)
    return dict(file=path.name,sha256=hashlib.sha256(path.read_bytes()).hexdigest(),
        camera=dict(origin=world(transform.translation),axes=[world(c) for c in transform.to_3x3().col],
                    fov=math.degrees(2*math.atan(frame.y/-frame.z)),lens_mm=cam.data.lens),
        sun=dict(direction=world(sun.matrix_world.to_3x3().col[2].normalized()),
                 color=list(sun.data.color),energy=sun.data.energy,angle=math.degrees(sun.data.angle)),
        ambient=ambient,exposure=2**scene.view_settings.exposure,points=lamps)

meta['source']=source_setup(s)
# These independent projections are only needed for checking the packed camera.
meta['projections']=[]
for p in [(-23,-12,0),(0,6,4.8),(17.35,7.57,7.89),(0,-14,0),(12,17,8)]:
    q=world_to_camera_view(s,s.camera,Vector(p))
    meta['projections'].append([*loc(p),q.x,1-q.y])

stats=[0,0,0]
def put(f,group,points,normals,colors,tex0,tex1,surface,indices):
    meta['groups'].append(group)
    f.write(struct.pack('<II',len(points),indices.size))
    for data in (points,normals,colors,tex0,tex1,surface,indices):f.write(data.tobytes(order='C'))
    stats[0]+=len(points);stats[1]+=len(indices);stats[2]+=1

graph=bpy.context.evaluated_depsgraph_get()
# The train translates along X. Testing each polygon's north / height interval
# against the carriage cross section covers its entire run, including the nose
# and roof. A vertex-only test can miss a branch spanning both rails.
garden=[o for o in s.objects if o.name.startswith('Grove') and not o.hide_render]
if garden:
    train=next(o for o in s.objects if o.name.startswith('03b /')).evaluated_get(graph)
    corners3=np.array([train.matrix_world @ Vector(c) for c in train.bound_box])
    track_lo=corners3.min(0)
    track_hi=corners3.max(0)
    foliage_gap=grove_gap=math.inf
    crossed=0

with (stage/'set.bin').open('wb') as fp:
    for obj in sorted(s.objects,key=lambda x:x.name):
        if obj.type!='MESH' or obj.hide_render:continue
        obj=obj.evaluated_get(graph)
        name=obj.name
        m=obj.data;m.calc_loop_triangles()
        root=name.split(' / ')[0]
        moving=root in ('Wheel','03b','Lantern','Flame','LeftDoor','RightDoor')
        if root=='Flame':root='Flame'+name.split()[-1]
        if root=='03b':root='Train'
        landmark=name.startswith('Landmark_')
        pos=arr(m.vertices,'co',np.float32,3)
        normal=arr(m.polygons,'normal',np.float32,3)
        vindex=arr(m.loops,'vertex_index',np.int32)
        face=arr(m.loop_triangles,'polygon_index',np.int32)
        basis=np.array(obj.matrix_world.to_3x3(),np.float32)
        if not np.array_equal(basis,np.eye(3)):
            pos=pos@basis.T
            normal=normal@np.linalg.inv(basis)
            normal/=np.maximum(np.linalg.norm(normal,axis=1,keepdims=True),1e-10)
        order=arr(m.loop_triangles,'loops',np.int32,3)
        if np.linalg.det(basis)>0:order=order[:,[0,2,1]]
        first=arr(m.polygons,'loop_start',np.int32)
        corners=np.repeat(np.arange(len(first),dtype=np.int32),np.diff(np.r_[first,len(m.loops)]))
        mid=arr(m.polygons,'material_index',np.int32)
        pts=pos[vindex]
        normals=normal[corners]
        if garden and root not in ('Train','03','LeftDoor','RightDoor'):
            pos_world=pts+np.asarray(obj.matrix_world.translation)
            low=np.minimum.reduceat(pos_world,first,axis=0)
            high=np.maximum.reduceat(pos_world,first,axis=0)
            occupied=(high[:,2]>=track_lo[2]-.06)&(low[:,2]<=track_hi[2]+.12)
            gap=np.maximum(track_lo[1]-high[:,1],low[:,1]-track_hi[1])
            crossed+=int(np.count_nonzero(occupied & (gap<.05)))
            leaves=np.array([m.get('family')=='leaf' for m in m.materials])[mid]
            if (occupied & leaves).any():
                foliage_gap=min(foliage_gap,float(gap[occupied & leaves].min()))
            if root.startswith('Grove'):
                grove_gap=min(grove_gap,float(gap.min()))
        color=np.ones((len(m.materials),4),np.float32)
        # Keep HDR strength (up to 27) and roughness without quantising them
        # into the 8-bit pigment or consuming the two geometric UV channels.
        surface=np.zeros((len(m.materials),2),'<f2')
        for i,mat in enumerate(m.materials):
            bsdf=next(n for n in mat.node_tree.nodes if n.type=='BSDF_PRINCIPLED')
            surface[i]=[bsdf.inputs['Emission Strength'].default_value,bsdf.inputs['Roughness'].default_value]
            if not landmark:
                h=mat.get('paint','FF00FF')
                color[i]=[int(h[j:j+2],16)/255 for j in range(0,6,2)]+[families.index(mat['family'])/255]
        # Hint fields are lengths within each polygon, not an atlas. This lets
        # the shader fit a hand-chipped bevel to blocks of many different sizes.
        if landmark:
            uv=arr(m.uv_layers.active.data,'uv',np.float32,2)
            uv[:,1]=1-uv[:,1]
            size=np.zeros_like(uv)
        else:
            axis=np.abs(normal).argmax(1)
            u=np.where(axis[corners]==0,pts[:,1],pts[:,0])
            v=np.where(axis[corners]==2,pts[:,1],pts[:,2])
            uv=np.stack([u,v],axis=1)
            lo=np.minimum.reduceat(uv,first,axis=0)
            hi=np.maximum.reduceat(uv,first,axis=0)
            uv-=lo[corners]
            size=(hi-lo)[corners]
        # Localise the heavy parts of the set. No face is split across cells.
        if landmark:
            tile=mid
        elif moving or root=="MillFrame" or root.startswith("Grove"):
            tile=np.zeros(len(mid),np.int32)
        else:
            c=pts[first,:2]
            # Keep dense streets and the square close to the radius of a
            # lamp. A local shadow then needs only the intersecting blocks.
            step=20.0 if root in ('05','09') else 12.0
            if garden and root in ('01','06'):
                step=6.0
            tile=np.floor((c[:,0]+step/2)/step).astype('i4')+100*np.floor((c[:,1]+step/2)/step).astype('i4')
        exp=coord(pts);nrm=coord(normals)
        # Remap only used corners. The winding reversal is for Godot CW fronts.
        ids=np.full(len(corners),-1,np.int32)
        for k in np.unique(tile):
            face_mask=tile==k; used=np.flatnonzero(face_mask[corners])
            ids[used]=np.arange(len(used))
            ind=ids[order[face_mask[face]]]
            if not len(ind):continue
            g=dict(name=f'{root}_{k}',origin=loc(obj.matrix_world.translation),kind='set')
            if landmark:
                material=m.materials[k];image=next(n.image for n in material.node_tree.nodes if n.type=='TEX_IMAGE')
                fname=(name+'_'+str(k)+'.png').lower()
                data=image.packed_file.data
                if data.startswith(b'\x89PNG'):
                    (texout/fname).write_bytes(data)
                else:
                    image.file_format='PNG';image.save(filepath=str(texout/fname))
                bsdf=next(n for n in material.node_tree.nodes if n.type=='BSDF_PRINCIPLED')
                g.update(kind='house',texture=fname,surface=material.name,
                         emission=list(bsdf.inputs['Emission Color'].default_value[:3]))
                if 'h_kage' in material.name:continue  # baked-in building shadow
            elif root=="MillFrame":
                g.update(name=root)
            elif moving:
                g.update(kind=root,name=root)
                if root.startswith("Flame"):
                    # Older sets have the same socket and point, 34 cm apart
                    # on an unscaled brazier. Never derive size from the sparks.
                    scale=obj.get("brazier_scale")
                    if scale is None:
                        ref=next(r for r in meta["lights"] if abs(r[4]-.44)<1e-4
                                 and abs(r[0]-g["origin"][0])<1e-3 and abs(r[2]-g["origin"][2])<1e-3)
                        scale=round((ref[1]-g["origin"][1])/.34,2)
                    g.update(brazier_scale=float(scale))
            material_ids=mid[corners[used]]
            put(fp,g,exp[used],nrm[used],color[material_ids],uv[used],size[used],surface[material_ids],ind)
        print('set',root,len(face),len(m.polygons))
if garden:
    # The leaf shader can move nine millimetres in the track-normal direction.
    safety=dict(trees=len(garden),garden_m=grove_gap-.009,leaves_m=foliage_gap-.009,intersections=crossed)
    print("Rail clearance",safety)
    if crossed or safety['garden_m'] < 1.5 or safety['leaves_m'] < .45:
        raise ValueError("The swept train envelope is obstructed")
    meta['source']['rail']=safety
(stage/'set.json').write_text(json.dumps(meta,ensure_ascii=False))
print('Total corners, triangles and chunks',stats)
