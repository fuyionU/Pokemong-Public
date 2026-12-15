shader_type spatial;
render_mode unshaded, cull_disabled, shadows_disabled;
uniform float seconds;
uniform float fuel = 1.;
varying flat float glow;
float hash(float x){
    vec3 p=fract(vec3(x)*vec3(.1031,.11369,.13787));
    p+=dot(p,p.yzx+19.19);
    return fract((p.x+p.y)*p.z);
}
void vertex(){
    // Each launch gets its own drift, lifetime and gap. Reset below the
    // visible threshold so a dying ember can never fall back into the bowl.
    float seed=INSTANCE_CUSTOM.x;
    float k=INSTANCE_CUSTOM.y;
    float clock=seconds*(.68+.64*hash(seed+18.))+hash(seed+74.);
    float age=fract(clock);
    float n=floor(clock)+seed;
    float a=hash(n+15.);
    float b=hash(n+392.);
    float rate=hash(n+79.);
    float life=age/(.34+.36*rate);
    float height=.24+life*(.49+.59*a);
    float fade=smoothstep(.0,.15,life)*(1.-smoothstep(.48,1.,life));
    glow=fade*step(.44,hash(n+183.))*smoothstep(.22,.88,fuel);
    float drift=(b-.44)*(.16+life*.35)+.046*life*life;
    vec3 p=MODEL_MATRIX[3].xyz+vec3(drift,height,(hash(n+9.)-.5)*.26)*k;
    vec2 r=vec2(.021,.034)*(.66+.74*rate)*sqrt(glow)*k;
    POSITION=PROJECTION_MATRIX*(VIEW_MATRIX*vec4(p,1.)+vec4(VERTEX.xy*r,0.,0.));
}
void fragment(){
    if(glow<.02 || abs(UV.x-.5)+abs(UV.y-.5)>.70)discard;
    ALBEDO=vec3(5.1,1.6,.18)*glow;
}
