shader_type spatial;
render_mode unshaded,cull_disabled,shadows_disabled;
uniform sampler2D ink : source_color, filter_linear, repeat_enable;
uniform float program_sec=0.;
uniform int zone=0;
uniform float luminance=0.89;
void fragment(){
    float time=mod(program_sec,12.);
    // The supplied first two pages advertise a fixed Hilbert vs Hilda final.
    // The practice venue uses the neutral championship banner.
    float page=2.;
    float x=fract(UV.x);
    vec3 col;
    float slope=abs(2.*x-1.);
    if(zone==0) {
        col=texture(ink,UV+vec2(0.,page/3.)).rgb;
        float sweep=fract(time*.43)*1.8-.4;
        float beam=slope+.084*(UV.y*3.-.5)-sweep;
        col+=max(0.,1.-abs(beam)*6.)*vec3(.02,.52,1.)*(.024+.29*col);
        col*=.988+.012*cos(51.*UV.y+time*3.);
    } else if(zone==1) {
        col=texture(ink,UV).rgb;
        col+=vec3(.04,.33,1.)*.21*exp(-9.*abs(slope-1.66*fract(time*.39)+.31));
    } else if(zone==2) {
        // Tile only the central tournament mark, keeping the training
        // matchup independent of the two names on the exhibition ribbon.
        col=texture(ink,vec2(.30+.4*fract(UV.x*2.),UV.y)).rgb;
        float fx=fract(UV.x-.5*program_sec);
        col+=col*.27*max(0.,1.-abs(fx-.5)*9.);
        col+=vec3(.07,.14,.19)*smoothstep(.835,.97,abs(2.*UV.y-1.))*(.5+.5*cos(12.56*fx));
    } else {
        col=texture(ink,UV).rgb;
    }
    ALBEDO=col*luminance;
}
