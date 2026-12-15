shader_type canvas_item;
render_mode unshaded;

// Camera rays meet an oblique 1672 × 941 mm cloth. All weave is in material
// coordinates so individual yarns stay pinned to the motif through the dolly.
uniform sampler2D dye : source_color, filter_linear_mipmap, repeat_disable;
uniform vec4 pose;
uniform float seconds;
uniform float focus_amount = 1.;
uniform float portal;
uniform float type_shade = 1.;
const vec2 atlas = vec2(1672., 941.);

float hash21(vec2 p) {
	vec3 v = fract(vec3(p.xyx) * vec3(.1031,.1030,.0973));
	v += dot(v, v.yzx + 33.33);
	return fract((v.x + v.y)*v.z);
}

void fragment() {
	vec2 p = (UV-.5)*vec2(1.,.5625);
	vec2 plane = vec2(p.x,1.115*p.y+pose.w*p.x)/(1.+.14*p.y-.08*p.x);
	vec2 mm = pose.xy + pose.z*plane;
	vec2 bend = vec2(sin(.031*mm.x+.012*mm.y),cos(mm.y*.018-.021*mm.x));
	mm += .51*bend;
	vec2 coord = mm/atlas;
	// Off-axis focus. A low-pass dye layer and the weave lose focus together.
	float depth = abs(p.y-.54*p.x);
	float blur = focus_amount*smoothstep(.085,.54,depth);
	// The town uses nearest-mip sampling. Blend two levels here so an
	// oblique depth-of-field ramp never turns into a visible straight seam.
	float soft = .08+2.12*blur+1.65*portal+.27*type_shade;
	vec3 colour = mix(textureLod(dye,coord,floor(soft)).rgb,
		textureLod(dye,coord,floor(soft)+1.).rgb,fract(soft));
	vec2 pitch = mm*vec2(.886,.750);
	pitch += .067*vec2(cos(mm.y*.38+mm.x*.22),sin(mm.x*.42-mm.y*.18));
	vec2 rib=cos(PI*pitch);
	float cross_yarn = .39*rib.x*rib.y;
	vec2 strand = abs(rib);
	float height = max(.85*strand.x+cross_yarn, strand.y-cross_yarn);
	float nap = hash21(floor(pitch+.5));
	float grain = hash21(floor(mm*1.7));
	float thread = .71+.395*height+.23*(nap-.5)+.085*(grain-.5);
	thread *= (.64+.55*strand.y)*(.8+.32*strand.x);
	float detail = (1.-.91*blur)*(1.-smoothstep(.32,.65,fwidth(pitch.x)));
	float rim = dot(p*vec2(1.5,2.55),p*vec2(1.5,2.55));
	float wash = .82+.25*cos(.012*mm.x-.007*mm.y+2.*seconds);
	vec2 bed=(p-vec2(0.,.066))*vec2(1.31,.82);
	float shade = 1.-.72*type_shade*exp(-11.*dot(bed,bed));
	vec3 warm = vec3(.98,.80,.63);
	colour *= mix(1.,thread,detail)*warm*(.86+.25*wash);
	colour += vec3(.06,.026,.008)*max(0.,1.-length((p+vec2(.35,.22))*2.));
	colour *= shade*exp(-1.92*rim);
	// A band of reflected gold passes over the yarn as the light shifts.
	float pool = sin(mm.x*.006 + mm.y*.002 - seconds*3.);
	colour += vec3(.072,.038,.008)*smoothstep(.82,1.,pool)*shade*(1.-rim);
	colour += vec3(.027,.012,.009);
	// The lit threads around the clock bloom and open onto the live town.
	float radius = length(p);
	float sweep = portal*.89-radius;
	float glow = sin(PI*portal);
	colour += vec3(1.,.71,.34) * glow * (.22+.74*exp(-12.*radius*radius));
	float open = smoothstep(-.2,.31,sweep)*smoothstep(.0,.5,portal);
	COLOR = vec4(colour,1.-open);
}
