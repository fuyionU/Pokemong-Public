shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_schlick_ggx;
uniform sampler2D tex : source_color, filter_nearest, repeat_enable;
uniform sampler2D grain : filter_nearest, repeat_enable;
uniform bool stone=false;
uniform bool painted=false;
uniform float metal=0.;
uniform float light=0.;
uniform float rough=.8;
#include "sightline.gdshaderinc"
void fragment(){
    if (blocks_trainer(VERTEX,FRAGCOORD.xy)) discard;
    vec3 col=pow(COLOR.rgb,vec3(2.2));
    if (painted){
        vec4 c=texture(tex,UV);
        if (c.a<.48){discard;}
        col=c.rgb;
    }
    if (stone){
        float brightness=texture(grain,UV).r*(255./140.);
        float f=1.-.34*smoothstep(.04,.13,length(fwidth(UV*16.)));
        col*=mix(1.,brightness,f)*.73;
        vec2 delta=vec2(texture(grain,UV+vec2(1./384.,0.)).r,texture(grain,UV+vec2(0.,1./384.)).r)*255./140.-brightness;
        NORMAL=normalize(NORMAL+vec3(delta,.0)*.103*f);
    }
    ALBEDO=col;
    EMISSION=col*light;
    ROUGHNESS=rough;
    METALLIC=metal;
}
