shader_type spatial;
render_mode cull_disabled,diffuse_lambert_wrap,specular_disabled;
uniform float program_sec=0.;
uniform sampler2D people : source_color,filter_nearest,repeat_disable;
void vertex(){
    // Tile boundaries select one of 64 native silhouettes. Vertices on cell
    // edges are handled by using the UV of the opaque box rather than its grid.
    vec2 xy=VERTEX.xz;
    float angle=atan(xy.y,xy.x);
    float wave=pow(max(0.,cos(angle-program_sec*.524)),22.);
    float lift=.046*(1.+sin(program_sec*5.4+2.*sin(4.*angle)))*wave;
    VERTEX.y+=lift;
}
void fragment(){
    vec4 ink=texture(people,UV);
    if (ink.a<.5) discard;
    ALBEDO=ink.rgb*.73;
    EMISSION=ink.rgb*vec3(.37,.36,.42);
    BACKLIGHT=ink.rgb*.28;
    ROUGHNESS=1.;
}
