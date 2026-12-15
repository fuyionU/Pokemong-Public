shader_type canvas_item;
render_mode unshaded;
uniform sampler2D exposed : hint_screen_texture, filter_linear_mipmap, repeat_disable;
uniform float night=1.;
void fragment(){
    vec2 a=UV*2.-1.;
    float r=dot(a*vec2(.91,1.),a*vec2(.91,1.));
    float v=smoothstep(.13,1.91,r);
    vec3 c=mix(vec3(.068,.027,.036),vec3(.060,.019,.125),night);
    vec3 src=textureLod(exposed,SCREEN_UV,0.).rgb;
    vec3 glow=textureLod(exposed,SCREEN_UV,3.15).rgb;
    vec3 air=textureLod(exposed,SCREEN_UV,5.).rgb;
    float light=dot(src,vec3(.24,.68,.08));
    vec3 dye=mix(vec3(.85,.76,.55),vec3(.32,.62,1.),night);
    src=mix(src,glow,.037+.027*v);
    src+=glow*glow*.094+air*dye*.083;
    src += vec3(.034,.014,.063)*night*pow(max(0.,1.-light),2.);
    src *= 1.0 - v*(.592+.052*night);
    src += c*v*.72;
    COLOR=vec4(src,1.);
}
