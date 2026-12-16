shader_type spatial;
render_mode unshaded, blend_add, depth_draw_never, depth_test_disabled, cull_front, fog_disabled, shadows_disabled;

uniform sampler2D scene_depth : hint_depth_texture, filter_nearest, repeat_disable;
uniform vec2 slope;
uniform vec4 tint : source_color;
uniform float gain;
uniform float seconds;
varying flat vec3 eye;
varying flat float radius;
varying flat float energy;
varying flat float phase;

void vertex() {
	eye = CAMERA_POSITION_WORLD - MODEL_MATRIX[3].xyz;
	phase = INSTANCE_CUSTOM.z;
	radius = INSTANCE_CUSTOM.x;
	energy = INSTANCE_CUSTOM.y * (.94 + .06 * sin(seconds * .32 + phase));
	// The sheared box only bounds the integration. Its sides don't render.
	VERTEX.y = VERTEX.y * 16. + 6.;
	VERTEX.xz = VERTEX.xz * 2. * radius + VERTEX.y * slope;
	// Reject whole shafts outside the depth fade, especially those that
	// would enclose the camera and needlessly shade the entire screen.
	vec3 back = INV_VIEW_MATRIX[2].xyz;
	float root_depth = dot(eye, back);
	float rise = dot(vec3(slope.x, 1., slope.y), back);
	float centre = root_depth - 6. * rise;
	float span = 8. * abs(rise) + radius;
	if (centre + span < 9. || centre - span > 33.) {
		VERTEX = vec3(0.);
	}
}

void fragment() {
	// Project the eye ray onto the ground along the shaft. The point nearest
	// the opening gives its depth; clip the chord at the first opaque surface.
	vec3 view = VERTEX / -VERTEX.z;
	vec3 ray = mat3(INV_VIEW_MATRIX) * view;
	vec2 p = eye.xz - eye.y * slope;
	vec2 v = ray.xz - ray.y * slope;
	float vv = max(dot(v,v), .0001);
	float t = -dot(p,v) / vv;
	vec2 offset = (p + v * t) / radius;
	float r2 = dot(offset,offset);
	float chord = radius * sqrt(max(0.,1.-r2) / vv);
	float depth = texture(scene_depth, SCREEN_UV).r;
	float surface = 1. / (INV_PROJECTION_MATRIX[2].w * depth + INV_PROJECTION_MATRIX[3].w);
	float through = smoothstep(-chord-.001, chord+.001, surface-t);
	float h = eye.y + ray.y * t;
	float fade = smoothstep(-1.3, 3.85, h) * (1. - smoothstep(9., 13., h));
	fade *= smoothstep(9., 17., t) * (1. - smoothstep(22., 33., t));
	float profile = max(0., 1.-r2);
	float strands = .86 + .09 * sin(offset.x * 14. + phase) + .05 * sin(offset.x * 27. - phase);
	ALBEDO = tint.rgb * gain * strands;
	ALPHA = energy * through * fade * profile * profile;
}
