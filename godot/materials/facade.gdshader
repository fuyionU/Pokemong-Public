shader_type spatial;
render_mode cull_disabled;
uniform sampler2D fabric : source_color, filter_nearest, repeat_enable;
uniform bool pane = false;
uniform bool source_material = false;
uniform vec3 source_emission = vec3(0.);
varying flat vec2 finish;
uniform float warmth = 1.;
uniform vec3 traveler = vec3(0.0,-50.0,0.);
uniform vec3 observer = vec3(0.);
varying vec3 world;
#include "occlusion.gdshaderinc"
void vertex() {
    finish=CUSTOM0.rg;
    world=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
}
void fragment() {
    vec4 sheet=texture(fabric,UV);
    if(sheet.a<.5 || cut_away(world,traveler,observer,FRAGCOORD.xy)) { discard; }
    vec3 col=sheet.rgb;
    ALBEDO=mix(col,vec3(dot(col,vec3(.23,.68,.09))),.19);
    ROUGHNESS=.8;
    SPECULAR=.22;
    if(pane) {
        float lit = smoothstep(.026,.34,dot(col,vec3(.2,.6,.2)));
        ALBEDO = mix(col,vec3(.12,.19,.25),.46);
        EMISSION=vec3(1.98,.82,.19)*lit*warmth;
    }
    if(source_material) {
        ALBEDO=pane ? mix(col*.4+vec3(.03,.07,.115),col,warmth) : col;
        ROUGHNESS=finish.y;
        EMISSION=source_emission*finish.x*warmth;
        SPECULAR=.5;
    }
}
