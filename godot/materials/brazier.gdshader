shader_type spatial;
render_mode unshaded, cull_back, shadows_disabled;

// One local unit is the size of this bowl. Density flows UP through a fixed
// volume; its origin is the bed of coals, even when the fire is dying down.
uniform sampler3D eddies : filter_linear, repeat_enable;
uniform float seconds;
uniform float fuel = 1.0;
instance uniform float hearth = 0.0;
instance uniform float heat = 1.0;
varying vec3 local;
varying vec3 ray;
varying flat float rise;

float gust(float n){
    vec3 p=fract((n+hearth*97.1)*vec3(.1031,.103,.0973));
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z)-.5;
}

void vertex(){
    VERTEX.y+=.50;
    local=VERTEX;
    ray=VERTEX-(inverse(MODEL_MATRIX)*vec4(CAMERA_POSITION_WORLD,1.0)).xyz;
    // Smooth gusts perturb the distance travelled, not the shape transform.
    // Their maximum slope is 1.5 * .148 * 1.62 < the slowest updraft.
    float epoch=seconds*1.62+hearth;
    float gust_distance=mix(gust(floor(epoch)),gust(floor(epoch)+1.),smoothstep(.0,1.,fract(epoch)));
    rise=seconds*(.93+.18*fract(hearth*1.37))+.148*gust_distance;
}
float sample_flow(vec3 q){
    return (textureLod(eddies,q,0.0).r-.5)*2.0;
}
void fragment(){
    vec3 d=normalize(ray);
    vec3 delta=(vec3(.50,.52,.50)-sign(d)*(local-vec3(0.,.50,0.)))/max(abs(d),vec3(.0001));
    float step_size=min(min(delta.x,delta.y),delta.z)/24.;
    vec3 stride=d*step_size;
    vec3 p=local+stride*.5;
    float height=.35+.65*smoothstep(.05,.75,fuel);
    float inv_height=1./height;
    vec3 phase=vec3(.37,.83,.61)*hearth+seconds*vec3(.013,0.,-.009);
    float peak=-1.;
    float front=10.;
    float optical=0.;
    for(int j=0;j<24;j++) {
        float h=max(p.y,0.)*inv_height;
        if(h<1. && dot(p.xz,p.xz)<.23) {
            float plume=smoothstep(.005,.74,h);
            float flow=h+.29*h*(1.-h)-rise;
            vec3 q=vec3(p.x*.49,flow*.238,p.z*.49)+phase;
            // Broad eddies turn the rising column. The base never slides.
            vec2 bend=vec2(sample_flow(q),sample_flow(q+vec3(.31,.19,.59)));
            vec2 xz=p.xz-(bend*.165+vec2(.034,-.012))*plume;
            vec3 streak=vec3(xz.x*1.36,flow*.48,xz.y*1.36)+phase;
            float tongue=sample_flow(streak+bend.x*.048);
            float edge=sample_flow(streak*1.92+vec3(.17,seconds*.134,.83));
            float noise=tongue*.222+edge*.061;
            float radius=.255-.37*h+.018*plume;
            float a=radius-length(xz)+noise*(.17+.83*plume);
            a=min(a,(.94-h)*.58);
            peak=max(peak,a);
            optical+=clamp(a*16.,0.,1.)*step_size;
            if(a>0.) front=min(front,(float(j)+.5)*step_size);
        }
        p+=stride;
    }
    if(peak<=0.) discard;
    // Write the first burning sample's depth, not the front of the bounds.
    vec4 clip=PROJECTION_MATRIX*VIEW_MATRIX*MODEL_MATRIX*vec4(local+d*front,1.);
    DEPTH=clip.z/clip.w;
    float hot=clamp(peak*3.1+optical*.71,0.,1.);
    float t=floor(hot*8.+.5)/8.;
    vec3 rim=vec3(1.44,.072,.004);
    vec3 body=vec3(5.28,1.18,.025);
    vec3 core=vec3(12.3,6.4,.97);
    vec3 light=mix(rim,body,smoothstep(.0,.45,t));
    light=mix(light,core,smoothstep(.29,1.,t));
    ALBEDO=light*heat*smoothstep(.055,.55,fuel);
}
