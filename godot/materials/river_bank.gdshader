shader_type spatial;
render_mode unshaded, cull_disabled, fog_disabled;
uniform float level;
uniform float night;
uniform float lit;
varying float height;
varying vec3 colour;
void vertex(){
	height=(MODEL_MATRIX*vec4(VERTEX,1.)).y-level;
	vec3 paint=pow(clamp(COLOR.rgb,0.,1.),vec3(2.2));
	float up=(MODEL_NORMAL_MATRIX*NORMAL).y;
	vec3 light=mix(vec3(.72,.78,.81),vec3(.13,.18,.39),night);
	colour=paint*light*(.65+.35*up);
	colour+=paint*min(CUSTOM0.x,5.)*lit;
}
void fragment(){
	if(height<0.) discard;
	ALBEDO=colour;
}
