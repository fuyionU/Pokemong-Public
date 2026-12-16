// Only the court borders receive the trainer's view-space centre.
// Leave the shadow pass and the rest of the stadium intact.
instance uniform vec3 trainer_view = vec3(0.);
bool blocks_trainer(vec3 p, vec2 pixel) {
    if (IN_SHADOW_PASS || trainer_view.z >= 0. || p.z < trainer_view.z + .45) return false;
    float depth = p.z / trainer_view.z;
    float r = length(p.xy - trainer_view.xy * depth) / max(.64,depth);
    if (r > 1.35) return false;
    float dither = fract(52.982 * fract(dot(floor(pixel),vec2(.06711,.00584))));
    return dither >= smoothstep(1.0,1.35,r);
}
