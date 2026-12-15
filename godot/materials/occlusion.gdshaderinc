// A narrow, depth-tested sightline only when the set would cover the head.
// The nearer parapet and feet keep their normal depth ordering.
bool cut_away(vec3 p, vec3 foot, vec3 eye, vec2 pixel) {
    // The reveal around the hero belongs to the player camera only.
    // A light still sees the intact roof, wall or canopy.
    if (IN_SHADOW_PASS) return false;
    vec3 head=foot+vec3(0.,.912,0.);
    vec3 axis=normalize(eye-head);
    if (abs(abs(p.x)-7.27)<.86 && p.z<-3.1 && p.z>-5.24 && p.y<8.33) return false;
    if (p.y < foot.y + .98) return false;
    float t=dot(p-head,axis);
    if(t<.46 || t>length(eye-head)) return false;
    vec3 normal=p-head-t*axis;
    float r=length(normal)/(1.0+.009*t);
    if (r>1.12) return false;
    float threshold = 1.-smoothstep(.47,1.07,r);
    float pattern = fract(52.982 * fract(dot(floor(pixel),vec2(.06711,.00584))));
    return pattern<threshold*smoothstep(.46,1.04,t)*.976;
}
