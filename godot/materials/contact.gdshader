shader_type spatial;
render_mode unshaded, cull_disabled, depth_draw_never, shadows_disabled;
void fragment(){
    float d=length((UV-.5)*2.);
    ALBEDO=vec3(.008,.004,.029);
    ALPHA=(1.-smoothstep(.21,.98,d))*.69;
}
