shader_type spatial;
render_mode cull_disabled, diffuse_burley;
uniform float seconds=0.;
uniform float night=1.;
varying vec3 p;
float noise2(vec2 uv) {
    vec3 q=fract(vec3(uv.xyx)*vec3(.1031,.103,.0973));
    q+=dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}
float value_noise(vec2 uv){
    vec2 f=fract(uv),i=floor(uv);
    f=f*f*(3.-2.*f);
    return mix(mix(noise2(i),noise2(i+vec2(1,0)),f.x),mix(noise2(i+vec2(0,1)),noise2(i+1.),f.x),f.y);
}
void vertex() {
    VERTEX.y+=.028*sin(VERTEX.x*2.3+VERTEX.z*4.7-seconds*1.9)+.018*sin(VERTEX.z*11.+seconds*1.93);
    p=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
}
void fragment(){
    vec2 q=floor(p.xz*19.)/19.;
    float ripple=value_noise(q*vec2(1.74,9.26)+vec2(seconds*.24,-seconds*1.28));
    float wash=value_noise(q*vec2(.54,2.19)+vec2(-seconds*.093,-seconds*.43));
    float a=floor((ripple*.54+wash*.46)*9.)/9.;
    float edge=1.-smoothstep(3.86,8.1,abs(p.x));
    float glint=pow(max(0.,ripple*.72+wash*.28),6.);
    float silver=exp(-pow(abs(q.x+wash*1.8-.76),2.)*.27);
    float light=exp(-pow(abs(abs(q.x)+wash*2.-6.92),2.)*1.97);
    vec3 pool=mix(vec3(.018,.156,.163),vec3(.004,.042,.108),night);
    ALBEDO=pool*(.42+a)*(.36+edge*.64);
    vec3 reflex=mix(vec3(.72,.89,.89),vec3(.115,.49,.99),night);
    EMISSION=pool*.31*edge + glint*(.14+silver*1.1)*reflex + vec3(1.6,.55,.11)*night*light*glint;
    NORMAL=normalize(NORMAL+mat3(VIEW_MATRIX)*vec3(.072*(wash-.5),0.,.24*(a-.5)));
    // A distant footprint covers several wavelets. Widen the lobe there
    // instead of reflecting the moon across the full width of the stream.
    float footprint=smoothstep(49.,87.,distance(CAMERA_POSITION_WORLD,p));
    ROUGHNESS=mix(.286,.518,footprint);
    SPECULAR=mix(.64,.156,footprint);
}
