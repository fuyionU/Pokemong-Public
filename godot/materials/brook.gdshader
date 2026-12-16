shader_type spatial;
render_mode cull_disabled, specular_disabled;

uniform sampler2D slopes : filter_linear_mipmap, repeat_enable;
uniform sampler2D banks : source_color, filter_linear, repeat_disable;
uniform float mirror_scale;
uniform float seconds;
uniform float night;
uniform vec3 sun;
uniform vec3 mill;
uniform vec4 sky : source_color;
varying vec3 world;
varying vec2 swell;

void vertex(){
	// Long gravity waves move the silhouette. The much shorter capillary
	// waves below only perturb reflection, so the mill keeps its clearance.
	vec2 k=vec2(1.18,3.26);
	vec2 l=vec2(-2.81,1.9);
	float a=dot(VERTEX.xz,k)-seconds*1.64;
	float b=dot(VERTEX.xz,l)-seconds*1.28;
	VERTEX.y+=.018*sin(a)+.011*sin(b);
	swell=-.018*k*cos(a)-.011*l*cos(b);
	world=(MODEL_MATRIX*vec4(VERTEX,1.)).xyz;
}

vec2 wave(vec2 uv){
	return texture(slopes,uv).rg*2.-1.;
}

void fragment(){
	vec2 p=world.xz;
	float t=seconds;
	vec2 wide=wave(p*vec2(.025,.091)+vec2(.004,-.025)*t);
	vec2 crossflow=wave(mat2(vec2(.77,.64),vec2(-.64,.77))*p*vec2(.062,.155)+vec2(.018,-.034)*t);
	vec2 fine=wave(p*vec2(.139,.369)+.022*wide-vec2(.024,.074)*t);
	vec2 slope=swell+vec2(.29,.56)*wide+.13*crossflow+vec2(.045,.09)*fine;
	// Short circular ripples spread away from the paddles in the mill race.
	vec2 delta=p-mill.xy;
	float radius=length(delta);
	float wake=(1.-smoothstep(.4,2.65,radius))*.088;
	slope+=wake*cos(radius*16.-mill.z)*delta/max(.25,radius);
	vec3 n=normalize(vec3(slope.x,1.,slope.y));
	vec3 v=normalize(CAMERA_POSITION_WORLD-world);
	vec3 r=reflect(-v,n);
	float grazing=1.-clamp(dot(n,v),0.,1.);
	float fresnel=.075+.925*pow(grazing,4.);
	float dusk=smoothstep(.06,.48,sky.r-sky.b);
	float deep=smoothstep(.35,1.,night)*(1.-dusk);

	// Overscanned planar reflection. Distort in camera space so the waves
	// stay anchored to the river when the player crosses the bridge.
	float tilt=-dot(slope,v.xz);
	vec2 bend=(mat3(VIEW_MATRIX)*vec3(slope.x,.65*tilt,slope.y)).xy;
	vec2 uv=(SCREEN_UV-.5)*vec2(-1.,1.)*mirror_scale+.5;
	vec4 scene=texture(banks,uv+clamp(bend*.23,vec2(-.074),vec2(.074)));
	float channel=1.-smoothstep(3.5,8.1,abs(p.x));
	float horizon=1.-smoothstep(.0,.69,abs(r.y));
	// Soften highlights that cover less than a pixel in the town overview.
	float far_view=smoothstep(.046,.125,length(fwidth(p)));
	float face=smoothstep(-.055,.065,tilt);
	face=mix(face,.48,.55*far_view);
	float crest=mix(smoothstep(.036,.133,tilt),.12,.72*far_view);
	vec3 high=mix(vec3(.053,.18,.31),vec3(.006,.021,.065),night);
	vec3 haze=mix(sky.rgb,vec3(.98,.33,.065),dusk);
	vec3 air=mix(high,haze,horizon*horizon);
	vec3 reflection=scene.rgb*.72+air*(1.-scene.a)*(.18+.57*face);
	vec3 water=mix(vec3(.006,.070,.085),vec3(.002,.018,.044),night);
	water*=(.48+.52*channel)*(.56+.55*face);
	// The low sun colours the opening between the banks. Broad reflected
	// sky grades into a narrow scattering path broken by individual crests.
	float dx=r.x-.085*sun.x;
	float band=exp(-dx*dx*12.)*channel;
	float streak=exp(-dx*dx*246.)*channel;
	vec3 gold=vec3(1.,.395,.082);
	vec3 glimmer=mix(vec3(.46,.82,1.),vec3(.25,.62,1.),deep);
	glimmer=mix(glimmer,gold,dusk);
	vec3 path=glimmer*(band*(.022+.36*face*face)+streak*(.03+1.46*crest));
	path*=mix(.52,1.55,dusk)*(.19+.81*horizon)*(1.-.47*scene.a)*(1.-.47*far_view);
	ALBEDO=water*.6;
	EMISSION=water*.46+reflection*(.16+.48*fresnel)+air*(.034+.12*fresnel)*face+path;
	NORMAL=mat3(VIEW_MATRIX)*n;
	ROUGHNESS=.28;
}

void light(){
	float ndl=max(dot(NORMAL,LIGHT),0.);
	vec3 incoming=LIGHT_COLOR*ATTENUATION;
	DIFFUSE_LIGHT+=incoming*ndl*.24;
	float alignment=clamp(dot(reflect(-LIGHT,NORMAL),VIEW),0.,1.);
	float gleam=pow(alignment,160.)+.11*pow(alignment,22.);
	SPECULAR_LIGHT+=min(incoming,vec3(4.))*gleam*.68;
}
