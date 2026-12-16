shader_type spatial;
render_mode specular_disabled;
varying vec3 local;
void vertex(){ local=VERTEX; }
void fragment(){
	vec3 sand=floor(local*224.);
	float grain=fract(sin(dot(sand,vec3(21.35,17.34,43.71)))*365.304);
	// At the edges of subpixel triangles a sample can extrapolate the
	// vertex attributes. Keep powers and material weights in their domains.
	vec3 colour=pow(clamp(COLOR.rgb,0.,1.),vec3(2.2));
	float glaze=clamp(UV.x,0.,1.);
	float flour = glaze < .4 ? clamp(UV.y,0.,1.)*smoothstep(.69,1.,grain) : 0.;
	if (UV.y > 1.5) {
		// Repeated lozenges with a fine double rim and separate foot ring.
		float t=UV2.y;
		vec3 paint=UV.y>3.5 ? vec3(.62,.055,.018) : (UV.y>2.5 ? vec3(.035,.107,.30) : vec3(.98,.61,.155));
		float a=abs(t-.53);
		float d=UV2.x + a*3.15;
		float dot_d=(1.-UV2.x)*.54 + a*3.;
		float design=min(min(abs(d-.67)-.115,d-.24),dot_d-.128);
		float ring=min(abs(a-.315)-.014,abs(a-.391)-.031);
		float edge=min(design*.21,ring);
		float feather=clamp(fwidth(edge)*.55,.003,.06);
		colour=mix(colour,paint,1.-smoothstep(-feather,feather,edge));
	} else if (UV.y < -.5) {
		float light=length((UV2-vec2(.27,-.36))*vec2(.84,1.6));
		colour+=vec3(.29,.148,.049)*(1.-smoothstep(.13,.3,light));
	}
	colour=mix(colour,vec3(1.,.82,.57),.65*flour);
	colour*=1.+(grain-.5)*mix(.34,.036,glaze);
	ALBEDO=clamp(colour,0.,1.);
	EMISSION=ALBEDO*vec3(.134,.119,.107);
	ROUGHNESS=mix(.82,.245,glaze);
}

// The shelf sits close to the pendant. Bound the direct light before
// depth of field and glow, with a broad highlight only on glazed pottery.
void light(){
	float diffuse=clamp(dot(NORMAL,LIGHT),0.,1.);
	vec3 energy=clamp(LIGHT_COLOR*ATTENUATION/PI,vec3(0.),vec3(1.5));
	DIFFUSE_LIGHT+=energy*diffuse;
	if(ROUGHNESS<.4){
		float shine=smoothstep(.92,1.,dot(reflect(-LIGHT,NORMAL),VIEW));
		SPECULAR_LIGHT+=energy*(.32*shine*diffuse);
	}
}
