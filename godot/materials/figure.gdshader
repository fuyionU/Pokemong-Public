shader_type spatial;
render_mode cull_disabled, diffuse_lambert_wrap, specular_disabled;
uniform sampler2D sheet : source_color, filter_nearest, repeat_disable;
uniform float count = 24.;
uniform float frame = 3.;
uniform float night = 1.;
uniform float lamps = 1.;
uniform vec2 grip_px = vec2(16.);
uniform vec2 front_grip = vec2(9.,23.);
uniform float hero = 0.;
void fragment(){
    vec2 uv = vec2((UV.x+frame)/count,UV.y);
    // The original near arm swings freely. The far arm reaches out as
    // the near one swings back. Mirror both poses for rightward travel.
    if (hero > .5 && frame >= 6.) {
        vec2 pixel = floor(UV * 32.);
        float side = frame >= 9. ? -1. : 1.;
        float x = side > 0. ? pixel.x : 31. - pixel.x;
        float hand_x = side > 0. ? grip_px.x : 32. - grip_px.x;
        vec2 arm = vec2(x - floor(hand_x), pixel.y - floor(grip_px.y));
        float step_pose = mod(frame, 3.);
        // Bend the elbow on the reach. On the return leave a pixel
        // between the free hand and the grip instead of covering it.
        if (step_pose == 1. && arm.x >= 2. && x < 12.) arm.y -= 1.;
        if (step_pose == 2.) {
            // The original far fist peeks out behind the shoulder here.
            if (x >= 19. && pixel.y >= 20. && pixel.y <= 22.) discard;
            if (x == 18. && pixel.y == 22.) uv.x -= side / (32. * count);
            if (x >= 13. && x <= 16. && pixel.y >= 22. && pixel.y <= 25.) {
                uv.x -= side * 3. / (32. * count);
            }
        }
        if (x < 13. && arm.x >= -1. && arm.y >= -2. && arm.y <= 1.) {
            if (arm.x <= 1. && arm.y == -2.) discard;
            vec2 cuff = front_grip + vec2(min(arm.x - 1., 1.), arm.y);
            uv = (cuff + vec2(3. * 32., 0.) + .5) / vec2(count * 32., 32.);
        }
    }
    vec4 sample_color = texture(sheet,uv);
    if(sample_color.a<.48) { discard; }
    vec3 ink = sample_color.rgb;
    // Half wrap of the upright card catches the key even when backlit.
    vec3 bevel = vec3((UV.x-.5)*1.16,(.56-UV.y)*.98,.0);
    NORMAL=normalize(NORMAL + bevel);
    vec3 bounce = mix(vec3(.28,.26,.23),vec3(.137,.152,.24),night);
    float pool = 1. - smoothstep(.05,.48,length(UV-grip_px/32.));
    ALBEDO=ink*.79;
    BACKLIGHT=ink*.33;
    EMISSION=ink*(bounce+pool*vec3(.69,.35,.07)*lamps*hero);
    ROUGHNESS=1.;
}
