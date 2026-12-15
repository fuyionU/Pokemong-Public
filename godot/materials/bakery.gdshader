shader_type spatial;
render_mode cull_disabled, diffuse_burley;
uniform float warmth = 1.;
varying vec3 grain;
void vertex() { grain=VERTEX; }
void fragment(){
	vec3 cell=floor(grain*vec3(36.,19.,34.));
	float d=fract(sin(dot(cell,vec3(49.13,1.78,21.6)))*738.653);
	vec3 dye=pow(COLOR.rgb,vec3(2.2));
	ALBEDO=dye*(.90+.2*d);
	ROUGHNESS=.82;
	SPECULAR=.21;
	EMISSION=dye*(.085+COLOR.a*mix(.29,2.65,warmth));
}
