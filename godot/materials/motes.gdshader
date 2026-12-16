shader_type spatial;
render_mode unshaded, cull_disabled, shadows_disabled;

// Individual points in the street and over the water. The opaque cutout keeps
// fog, object occlusion and the depth of field consistent with the scenery.
uniform float seconds = 0.;
uniform float dimmer = 1.;
varying flat float phase;
varying flat float tint;
void vertex(){
    vec4 seed = INSTANCE_CUSTOM;
    float t = seed.z*6.283185 + seconds*(.49 + .34*seed.y);
    phase=.52+.48*sin(t*2.13+seed.w*16.);
    tint=seed.w;
    vec3 offset=vec3(sin(t*.88)*.46,cos(t*.92+seed.x*4.)*.28,sin(t*.47)*.154);
    vec3 origin=MODEL_MATRIX[3].xyz;
    float speck=(.011+seed.x*.028)*(.37+.64*phase);
    // Shrink foreground dust before the bakery push-in magnifies it.
    vec4 centre=VIEW_MATRIX*vec4(origin+offset,1.);
    speck*=smoothstep(7.5,11.,-centre.z);
    POSITION=PROJECTION_MATRIX*(centre+vec4(VERTEX.xy*speck,0.,0.));
}
void fragment(){
    vec2 r = abs(UV-.5);
    if(r.x+r.y>.78 || phase<.04) { discard; }
    vec3 tint_day = mix(vec3(.81,.78,.49),vec3(1.,.91,.74),tint);
    vec3 tint_night = tint<.32 ? vec3(.13,.72,.98) : vec3(1.,.59,.195);
    ALBEDO = mix(tint_day,tint_night,dimmer);
    EMISSION = mix(tint_day,tint_night,dimmer) * phase * (.31+dimmer*2.56);
}
