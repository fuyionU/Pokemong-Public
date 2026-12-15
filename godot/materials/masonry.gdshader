shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;

uniform float warmth : hint_range(0.0,1.0) = 1.0;
uniform float seconds = 0.0;
uniform bool source_material = false;
uniform vec3 traveler = vec3(0.0, -50.0, 0.0);
uniform vec3 observer = vec3(0.0);
varying vec3 world;
varying vec3 face_normal;
varying flat float family;
varying flat vec2 finish;

// The face tags and real edge distances come from export_set.py. Sample by
// world-space texels, so the pigments stay on the blocks when the camera pans.
float hash(vec2 p) {
    vec3 x = fract(vec3(p.xyx) * vec3(.1031, .1030, .0973));
    x += dot(x, x.yzx + 33.33);
    return fract((x.x + x.y) * x.z);
}
#include "foliage.gdshaderinc"
void vertex() {
    family = floor(COLOR.a * 255.0 + .5);
    finish = CUSTOM0.rg;
    vec3 v = (MODEL_MATRIX * vec4(VERTEX,1.0)).xyz;
    VERTEX += wind_offset(v,family,seconds);
    world = (MODEL_MATRIX * vec4(VERTEX,1.0)).xyz;
    face_normal = MODEL_NORMAL_MATRIX * NORMAL;
}
#include "occlusion.gdshaderinc"
void fragment() {
    if (cut_away(world,traveler,observer,FRAGCOORD.xy)) { discard; }
    int f = int(family);
    vec3 pigment = pow(max(COLOR.rgb,vec3(.005)),vec3(2.2));
    vec3 paint = pigment;
    vec3 N = normalize(face_normal);
    vec3 an = abs(N);
    vec2 plane = an.y > max(an.x,an.z) ? vec2(world.x,-world.z) : (an.x>an.z ? world.zy : world.xy);
    vec2 p = floor(plane * (source_material ? 1.0/.055 : 24.0));
    float coarse = hash(floor(p/6.0));
    float small = hash(floor(p/2.0));
    float grain = hash(p);
    float cloud = hash(floor(p/17.0));
    float d = (grain-.5)*.36 + (small-.5)*.34 + (coarse-.5)*.30 + (cloud-.5)*.24;
    float rough = .88;
    float metal = 0.0;
    vec3 emission = vec3(0.0);
    if (source_material) {
        // The source uses a snapped, six-stop ramp on the textured stone,
        // timber and plaster only. Other painted faces keep their flat colour.
        bool textured=(f>=1 && f<=7) || f==10;
        float n=.5+.55*d;
        float value=n<.328 ? .39 : n<.438 ? .60 : n<.5 ? .79 :
                    n<.579 ? .94 : n<.66 ? 1.16 : 1.43;
        pigment=paint*(textured ? value : 1.0);
        emission=paint*finish.x*warmth;
        rough=finish.y;
        metal=0.;
        // Fade subpixel noise in wide views, as in a sampled Eevee render.
        float detail=1.0-.34*smoothstep(.04,.13,length(fwidth(plane)));
        pigment=mix(paint*.94,pigment,textured?detail:1.);
        // At noon the warm window material reads as reflected sky.
        if (f==12) pigment=mix(vec3(.08,.142,.20),pigment,warmth);
        vec2 g=vec2(hash(p+vec2(1,0)),hash(p+vec2(0,1)))-vec2(grain);
        vec3 offset=an.y>.65 ? vec3(g.x,0.,g.y) : (an.x>.65 ? vec3(0.,g.y,g.x) : vec3(g,0.));
        if (textured) NORMAL=normalize(NORMAL+mat3(VIEW_MATRIX)*offset*.06*detail);
    } else if (f == 1 || f == 2 || f == 3 || f == 4) {
        // Broken mortar, glints on the lit lip and wear near the toe of walls.
        vec2 edge = min(UV,UV2-UV);
        float gap = min(edge.x,edge.y);
        float rim = step(.115,min(UV2.x,UV2.y)) * (1.0-step(.022+.012*(small-.5),gap));
        float light_lip = float(UV.y > UV2.y - .033 || UV.x < .022);
        float k = .98 + floor(d*12.0+.5)/12.0;
        k *= 1.0 + rim * mix(-.31,.25,light_lip);
        if (grain > .915 && small > .73) k *= .6;
        if (grain < .042 && coarse < .42) k *= 1.36;
        if (f==3) {
            k = mix(1., k, .82);
            rough = clamp(.58+d*.4, .39, .9);
            pigment = mix(pigment,vec3(.32,.277,.246),.19);
        } else {
            rough = f==2 ? .61 : .79;
            if (f==1 && hash(floor(plane*1.6)) > .68 && small > .63)
                pigment=mix(pigment,pigment*vec3(.59,.81,.47),.59);
        }
        if (f==4) k*= .91+coarse*.18;
        pigment *= k * (f==3 ? .78 : 1.04);
        // Each pigment step picks up a slightly different grazing highlight.
        vec2 g=vec2(hash(p+vec2(1,0)),hash(p+vec2(0,1)))-vec2(grain);
        vec3 delta = an.y>.65 ? vec3(g.x,0.,g.y) : (an.x>.65 ? vec3(0.,g.y,g.x) : vec3(g,0.));
        NORMAL = normalize(NORMAL + mat3(VIEW_MATRIX)*delta*(.085+.095*rim));
    } else if (f==6 || f==7 || f==10 || f==5) {
        float line = hash(floor(p/vec2(6.,1.)));
        pigment *= .98 + (f==6 ? .5*(line-.5) : 0.) + floor(d*10.)*.1;
        if(f==7) {
            rough=.55;
            pigment *= mix(.65,1.21,smoothstep(.0,.10,UV.y));
        }
    } else if (f==8 || f==9) {
        pigment = mix(pigment,vec3(dot(pigment,vec3(.33,.59,.08))),.17)*(.81+floor(d*13.)*.064);
        // Soft light wrap for clusters of crossed leaves.
        NORMAL = normalize(NORMAL*.61 + mat3(VIEW_MATRIX)*vec3(0.,.82,0.));
        rough=.94;
        BACKLIGHT=pigment*.37;
    } else if (f==11) {
        metal=.4; rough=.42;
        pigment *= 1.1 + d*.56;
    } else if (f==12 || f==13) {
        vec3 pane = mix(vec3(.058,.105,.14),vec3(.106,.161,.21),cloud);
        float on = f==12 ? warmth : 0.;
        float illum = mix(.66,1.,smoothstep(.0,.4,UV.y));
        emission = pigment * vec3(2.43,1.82,1.35) * on * illum;
        pigment = mix(pane,pigment*.68,on);
        rough=.29; metal=.16;
    } else if (f==14 || f==15 || f==16) {
        emission=pigment * (f==15 ? 10.5 : (f==14 ? 3.1 : 1.6)) * warmth;
        pigment = mix(pigment*.69,pigment,warmth);
    } else {
        pigment *= 1.0 + d*.47;
    }
    ALBEDO=pigment;
    EMISSION=emission;
    METALLIC=metal;
    ROUGHNESS=rough;
    SPECULAR=source_material ? .5 : .34;
}
