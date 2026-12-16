shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_disabled;

uniform float program_sec = 0.0;
uniform sampler2D grain : filter_nearest, repeat_enable;

// Displacement and the two slopes of one travelling wave. The same parameters
// drive the Blender shape keys in 制作/borders.py. p = east, south, drop.
mat3 wave(vec3 p, float time, vec3 rate, vec3 sine, vec3 cosine) {
    float phase = time - dot(p,rate);
    float s = sin(phase);
    float c = cos(phase);
    vec3 offset = sine*s + cosine*c;
    vec3 slope = (cosine*s - sine*c)*p.z;
    return mat3(offset*p.z, slope*rate.x, offset+slope*rate.z);
}

void vertex() {
    float t = program_sec * (TAU / 12.0);
    float v = UV.y;
    vec3 p = vec3(VERTEX.xz, v);
    // Slow gusts cross the stadium. Finer waves arrive later at the hem.
    mat3 wind = wave(p, 2.0*t, vec3(.42,.28,1.9), vec3(.128,.052,-.207), vec3(.073,0.,0.))
              + wave(p, 5.0*t, vec3(.79,.34,4.8), vec3(.084,.033,-.136), vec3(-.024,.014,0.))
              + wave(p, 8.0*t, vec3(2.28,.66,6.1), vec3(.033,.013,-.102), vec3(0.,.023,0.))
              + wave(p,13.0*t, vec3(5.37,.68,8.6), vec3(0.,0.,-.052), vec3(0.,.022,0.))
              + wave(p,19.0*t, vec3(8.65,.83,12.), vec3(0.,0.,-.021), vec3(0.,.012,0.));

    // Tangents of the gathered fabric, using the mean width of the two sizes.
    // Shade continuously across the star seams, even in a close-up.
    float side = sign(p.x);
    float pleat = cos(8.*UV.x+2.*v)*min(1.,5.*v);
    vec3 across = vec3(1.,0.,-.343*side*pleat) + wind[1];
    vec3 down = vec3(.38*side*v,-2.92,-.31-.112*pleat) + wind[2];
    NORMAL = normalize(cross(down,across));
    VERTEX += wind[0];
}

#include "sightline.gdshaderinc"
void fragment() {
    if (blocks_trainer(VERTEX,FRAGCOORD.xy)) discard;
    if (dot(NORMAL,VIEW)<0.) NORMAL = -NORMAL;
    float weave = texture(grain,UV*vec2(.15,.33)).r;
    vec3 dye = pow(COLOR.rgb, vec3(2.2)) * (.61 + .49*weave);
    ALBEDO = dye;
    EMISSION = dye*.105;
    BACKLIGHT = dye*.17;
    ROUGHNESS = .93;
}
