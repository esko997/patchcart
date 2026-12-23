package org.patchcart.core

/**
 * Rich, musician-friendly blurbs, usage guides, and starter patch ideas for every PatchCart module.
 * Shown in the split-pane `+MOD` / `REPLACE` browser and the Annotated Blueprint Modal (`MODULE_GUIDE`).
 */
data class ModuleGuideEntry(
    val summary: String,
    val howToUse: String,
    val patchTip: String,
)

object ModuleGuides {

    fun guideFor(kind: ModuleKind): ModuleGuideEntry = when (kind) {
        ModuleKind.VCO_COMPLEX -> ModuleGuideEntry(
            "Full-range analog oscillator with Saw, Triangle, and Pulse cores, built-in wavefolder, sub-octave, and pure sine.",
            "Set base pitch with FREQ (snaps on C4 & A440). Turn FOLD for harmonic bite, or patch an envelope into FLD/FM.",
            "Patch SEQ·8 PITCH -> V/O, OUT -> VCF·1 IN, and modulate FLD with a slow LFO·1 for breathing basslines.",
        )
        ModuleKind.VCF_SVF -> ModuleGuideEntry(
            "Zero-delay feedback 12dB state-variable filter with simultaneous Low-Pass, Band-Pass, and High-Pass outputs.",
            "Sweep CUT and push RES near self-oscillation. ENV scales incoming filter envelope CV; DRIVE adds warm grit.",
            "Run VCO·1 OUT -> IN and ENV·2 ENV -> CV. Try BP out for vocal leads or HP out for crisp percussion.",
        )
        ModuleKind.ENV_FUNC -> ModuleGuideEntry(
            "Versatile attack/decay function generator, slew limiter, and cycling LFO with an End-of-Cycle trigger output.",
            "Trigger TRIG for one-shot envelopes, toggle CYC to self-oscillate, or tap PING to manually kick off a loop.",
            "Krell classic: patch EOC -> NOIS·1 CKA, S&H A -> VCO pitch & ENV MOD, and EOC back into TRIG!",
        )
        ModuleKind.LFO_NOISE -> ModuleGuideEntry(
            "Dual-phase LFO with 5 selectable shapes plus internal white noise and a clocked Sample & Hold output.",
            "Pick SINE/TRI/SAW/SQR/S&H, dial RATE and DEPTH. OUT A and OUT B run out-of-phase for stereo movement.",
            "Send S&H -> QNT·2 IN 1 for instant generative quantized melodies, or OUT A -> VCF·1 FM.",
        )
        ModuleKind.SEQ_8 -> ModuleGuideEntry(
            "Classic 8-step melodic pitch and gate sequencer with internal BPM clock and per-step gate toggle buttons.",
            "Drag bars (or Hold A + Stick) to set pitch per step; tap the ●/○ dots below each bar (or press B) to mute steps.",
            "Patch PITCH -> VCO V/O and GATE -> ENV·2 GATE. Patch CLK -> CLK·D to drive drums in lockstep.",
        )
        ModuleKind.BUS_6 -> ModuleGuideEntry(
            "6-channel zero-latency virtual bus linking signals cleanly across skiffs, rows, or dual handheld displays.",
            "Tap the BANK button to select Bank A (B1-6), B (B7-12), C (B13-18), or D (B19-24) for 24 total rails.",
            "Place a Bank A BUS·6 in Skiff A and another in Skiff B: anything sent to SEND B1 appears at RECV B1!",
        )
        ModuleKind.OUT_MASTER -> ModuleGuideEntry(
            "Final stereo master output stage with soft analog tape limiting and live left/right peak meters.",
            "Patch mono into IN L (auto-normals to both ears) or stereo into IN L + IN R. Keep GAIN in the green/gold zone.",
            "Feed your final MIX·4 or stereo FX (DLY·1 / REV·1) here. Use L3 / L2+↑ / MUTE to silence instantly.",
        )
        ModuleKind.VCA_MIX -> ModuleGuideEntry(
            "Dual voltage-controlled amplifiers with Lin/Exp response switch plus two extra aux inputs summed to MIX.",
            "Patch audio into IN 1 and an envelope into CV 1. Raising LVL opens a manual bias offset even without CV.",
            "Use VCA 1 for your main synth voice and VCA 2 to modulate LFO depth dynamically with a second envelope.",
        )
        ModuleKind.DLY_BBD -> ModuleGuideEntry(
            "Warm stereo bucket-brigade and tape echo with clock-warping pitch artifacts, feedback, and stereo spread.",
            "Dial TIME for rhythmic slapback or long washes, FDBK for repeats, and TONE to darken echoes like analog tape.",
            "Patch a slow LFO into TIME CV for lush chorus/vibrato tape warble, or crank FDBK for dub self-oscillation.",
        )
        ModuleKind.KEYS_PAD -> ModuleGuideEntry(
            "Playable 1-octave capacitive touch keyboard with octave transpose and a live 2D X/Y expression pad.",
            "Tap or drag across the keys for V/OCT + GATE. Slide your finger on the XY pad to sweep two CVs at once.",
            "Patch V/O -> VCO, GATE -> ENV, PAD X -> Filter Cutoff, and PAD Y -> Wavefold or Reverb Mix.",
        )
        ModuleKind.REC_WAV -> ModuleGuideEntry(
            "Lock-free 24-bit stereo WAV tape recorder with live scrolling waveform strip and buffered stereo thru.",
            "Patch stereo audio into IN L/R, tap REC to capture a take, and tap SAVE to write a clean 24-bit WAV file.",
            "Place REC·1 right before OUT·M using THRU L/R, or feed it from BUS·6 channels 5-6 to record live jams.",
        )
        ModuleKind.VCO_TZFM -> ModuleGuideEntry(
            "Linear thru-zero FM and hard-sync analog oscillator capable of glassy bells, woody plucks, and metallic growls.",
            "Patch another oscillator's sine into TZFM and sweep IDX for phase-reversing FM that stays cleanly in tune.",
            "Patch VCO·1 SIN -> TZFM and SYNC together, then modulate IDX with an envelope for punchy FM bass.",
        )
        ModuleKind.VCF_LADDER -> ModuleGuideEntry(
            "Classic 24dB/oct transistor ladder low-pass filter that also switches into an all-pass resonant phaser.",
            "Drive the input with DRV for warm compression; switch between 24dB LADDER and PHASER mode at the top.",
            "Self-oscillate RES in Ladder mode to create a deep sub-bass sine kick when pinged by a snappy trigger.",
        )
        ModuleKind.ENV_ADSR -> ModuleGuideEntry(
            "Four-stage Attack, Decay, Sustain, Release envelope generator with normal and inverted outputs.",
            "Feed a gate into GATE to hold the Sustain level; patch a second trigger into RETRIG for legato re-attacks.",
            "Send ENV to VCA and INV (inverted) to filter cutoff or pitch for expressive ducking and swells.",
        )
        ModuleKind.FOLD_RING -> ModuleGuideEntry(
            "Multi-stage West Coast wavefolder paired with a 4-quadrant analog ring modulator.",
            "Send one VCO to IN X for rich folded overtones; patch a second VCO to IN Y for metallic RING sidebands.",
            "Modulate FOLD CV with an envelope for dynamic brass/timbre swells without needing a filter!",
        )
        ModuleKind.REV_SPRING -> ModuleGuideEntry(
            "Dual-mode stereo reverb switching between twangy vintage Spring Tank and expansive FDN Space hall.",
            "Dial DEC for tail length, DAMP to tame highs, and MIX for dry/wet balance. Toggle SPR/SPC at the top.",
            "Send percussive plucks or clangs into Spring mode for dub splash, or chords into Space for huge pads.",
        )
        ModuleKind.CLK_LOGIC -> ModuleGuideEntry(
            "Clock divider (/2, /4, /8), Boolean gate logic (AND/XOR), and a Bernoulli probabilistic coin-flip gate.",
            "Feed any master clock into CLK. Turn PROB left/right to steer triggers probabilistically between CH A and CH B.",
            "Send CH A to a kick and CH B to a bongo/fill so beats subtly evolve on every single bar.",
        )
        ModuleKind.UTIL_ATTEN -> ModuleGuideEntry(
            "Dual bipolar attenuverter with DC voltage offset plus a 1-to-3 precision buffered multiple.",
            "Turn knobs past center (+100%) to pass signal normally, or below center (-100%) to invert any CV or LFO.",
            "Always drop UTIL·1 between a wide ±5V LFO and a pitch/filter CV jack to dial in subtle, musical depth.",
        )
        ModuleKind.A151_SWITCH -> ModuleGuideEntry(
            "4-step bidirectional sequential switch that routes 4 inputs to 1 output (or 1 input across 4 outputs).",
            "Clock CLK to step through channels 1..4; pick 2, 3, or 4 active steps with the STEPS button.",
            "Feed 4 different LFOs or sequencer notes into IN 1-4 and clock on every bar to build a 32-step melody!",
        )
        ModuleKind.A156_QUANT -> ModuleGuideEntry(
            "Dual-channel 1V/oct musical scale quantizer with root key transpose and note-change trigger output.",
            "Tap or Hold A on SCALE and ROOT to pick your key. Patch any unquantized CV/LFO into IN 1 -> Q1.",
            "Patch CHG TRG to an envelope TRIG so your synth automatically plucks every time the melody moves notes!",
        )
        ModuleKind.A170_SLEW -> ModuleGuideEntry(
            "Dual slew limiter / portamento glide processor with independent Rise and Fall times on Channel 1.",
            "Patch a stepped pitch sequence into IN 1 for smooth 303-style slides, or into a gate to turn gates into AR envelopes.",
            "Set fast RISE and slow FALL on stepped random CV to create cascading falling pitch envelopes.",
        )
        ModuleKind.ADD_PREC -> ModuleGuideEntry(
            "Precision calibrated 1V/oct voltage adder with ±3 octave transpose switch and per-channel mute buttons.",
            "Sum two pitch sequencers or a keyboard + sequencer without drifting out of tune; toggle channels live!",
            "Patch SEQ·8 into IN 1 and PROG·4 ROOT into IN 2 to transpose your bassline across a 4-bar chord progression.",
        )
        ModuleKind.SW_MULT -> ModuleGuideEntry(
            "4-channel switched multiple and live performance router with manual/CV channel toggles and a master SUM.",
            "Tap CH 1-4 buttons (or patch gates to TOG 1-4) to drop voices, clocks, or modulation in and out live.",
            "Great in MACR Perform mode: SM·4 switches automatically appear as big tactile live performance pads!",
        )
        ModuleKind.LFSR_REG -> ModuleGuideEntry(
            "Clocked 8-bit linear feedback shift register generating stepped melodies, rhythmic bit-gates, and digital noise.",
            "Patch a clock to CLK and adjust PROB/TAPS. DAC outputs stepped CV while BIT 0/3/7 fire linked rhythms.",
            "Clock LFSR·1 at audio rate from a VCO to unlock gnarly retro arcade noise and metallic percussion.",
        )
        ModuleKind.CXO_DUAL -> ModuleGuideEntry(
            "West Coast dual complex oscillator: Modulator VCO hard-wired into Carrier VCO FM + wavefolder timbre bus.",
            "Tune CAR and MOD to harmonic ratios (try EDIT -> Ratio), sweep FM and FOLD for rich organic timbres.",
            "Patch TIMBRE into LPG·2 for instant classic West Coast bongos, plucks, and singing metallic leads.",
        )
        ModuleKind.LPG_DUAL -> ModuleGuideEntry(
            "Dual vactrol low-pass gate with natural sluggish opto-cell decay (LP Filter, Both LPG, or VCA modes).",
            "Strike CV 1/2 with short triggers (no envelope needed!) for organic wooden rings that soften as they fade.",
            "Feed CXO·1 or PLUK·1 into IN 1 and ping CV 1 from EUCL·4 or GRID·8 for effortless acoustic groove.",
        )
        ModuleKind.QAD_ENV -> ModuleGuideEntry(
            "Quad cascading Attack/Decay envelope bank where each envelope can automatically trigger the next in chain.",
            "Toggle CASC to chain envelopes 1->2->3->4 into complex multi-peak contours, or LOOP for quad modulation.",
            "Patch MIX to filter cutoff while cascading 4 different decay times for rippling rhythmic filter animations.",
        )
        ModuleKind.SCOP_CRT -> ModuleGuideEntry(
            "Dual-trace phosphor CRT oscilloscope with Time-Y waveform view and X/Y Lissajous phase mode.",
            "Patch any audio or CV into CH A and CH B (THRU A/B pass audio untouched). Toggle XY for vector Lissajous.",
            "Patch QUAD·L L1 & L2 (90° quadrature) into CH A & B in XY mode to draw glowing geometric circles!",
        )
        ModuleKind.COMP_RECT -> ModuleGuideEntry(
            "Analog window comparator paired with full-wave (|A|) and half-wave (+A) precision rectifiers.",
            "Derive gates whenever an LFO or audio signal crosses THRESH/WIN, or double frequencies via FULL |A|.",
            "Feed a triangle LFO into IN A and use WINDOW gate to trigger fills only during the middle of a sweep.",
        )
        ModuleKind.POL_SCALE -> ModuleGuideEntry(
            "Dual CV-controllable bipolar polarizer/attenuverter with active SUM and DIFF matrix outputs.",
            "Invert, scale, or ring-modulate control voltages dynamically using CV A and CV B.",
            "Patch an LFO to IN A and a second slow LFO to CV A so your vibrato smoothly fades in and flips polarity.",
        )
        ModuleKind.MIC_ENV -> ModuleGuideEntry(
            "Live microphone preamp (or external signal override) with envelope follower CV and threshold gate extractor.",
            "Tap LIVE to enable mic input, or patch any synth/drum into EXT IN to extract an envelope & rhythmic gate.",
            "Patch a drum loop into EXT IN and route ENV (inverted via UTIL·1) to a pad's VCA for instant sidechain ducking!",
        )
        ModuleKind.MIX_4 -> ModuleGuideEntry(
            "4-channel stereo performance mixer with per-channel level, CV-able stereo panning, and live mute buttons.",
            "Blend up to 4 voices or drums cleanly into OUT L/R; tap M1-M4 for live drop-ins (also mirrored in MACR!).",
            "Modulate PAN 1-4 CV with QUAD·L outputs to spin 4 voices in slow opposing stereo orbits.",
        )
        ModuleKind.EUCL_4 -> ModuleGuideEntry(
            "Quad Euclidean rhythm generator distributing K hits as evenly as possible across N steps per channel.",
            "Set STEPS, HITS, and ROT per lane. ACCENT fires automatically whenever 2 or more lanes hit together!",
            "Try 5/16 Kick, 3/8 Snare, 7/12 Hat, and 4/9 Bongo for hypnotic polyrhythms with zero programming.",
        )
        ModuleKind.NOIS_SH -> ModuleGuideEntry(
            "4-color noise generator (White, Pink, Red, 6-osc Metallic) plus dual external-clocked Sample & Hold / Track & Hold.",
            "Patch a clock to CKA and any CV to INA (unpatched normals to white noise) to hold stepped voltages at S&H A.",
            "Use CH B in T&H mode to freeze a melody whenever a gate goes low, or tap MTL out for crisp hi-hats.",
        )
        ModuleKind.XFAD_2 -> ModuleGuideEntry(
            "Dual voltage-controlled crossfader blending smoothly between inputs A and B in Linear CV or Equal-Power Audio mode.",
            "Turn A↔B manually or patch an LFO/envelope into CV 1/2 to morph between two oscillators or filter outputs.",
            "Switch to EQ-POWER for audio crossfading (zero volume dip in the middle) or LIN CV for modulation morphs.",
        )
        ModuleKind.BOOL_4 -> ModuleGuideEntry(
            "Simultaneous Boolean gate logic (AND, OR, XOR) and continuous analog voltage logic (MIN, MAX, AVG).",
            "Patch two rhythmic clocks for instant interlocking XOR grooves, or two LFOs into MIN/MAX for complex curves.",
            "Feed two pitch sequences into IN A & IN B and take AVG or MAX for instant contrapuntal harmony lines!",
        )
        ModuleKind.FFB_4 -> ModuleGuideEntry(
            "4-band fixed resonant filter bank with global spectral shift and stereo Odd (1+3) / Even (2+4) outputs.",
            "Sculpt tone across LOW, LMID, HMID, and HIGH bands; sweep SHIFT (or patch SHIFT CV) to glide all bands at once.",
            "Patch ODD to Left and EVEN to Right in MIX·4 to turn any mono oscillator into a lush spectral stereo field.",
        )
        ModuleKind.VCF_JUNE -> ModuleGuideEntry(
            "Warm 24dB OTA low-pass filter with 4-position static bass HPF switch and lush stereo BBD chorus I/II.",
            "Patch any saw/pulse VCO in, enable CHR I or II, and route OUT L & R straight to stereo mix or OUT·M.",
            "Instant vintage poly-synth sheen: keep RES around 35% and engage Chorus II on pads and arpeggios.",
        )
        ModuleKind.VCF_SK20 -> ModuleGuideEntry(
            "Aggressive dual resonant High-Pass + Low-Pass filter with diode-clipped screaming peaks and pre-drive.",
            "Push HP PK right at your bass fundamental for earth-shaking sub weight while sweeping LP for vocal growls.",
            "Patch two different envelopes into HP CV and LP CV for dual-formant acid shrieks.",
        )
        ModuleKind.PLL_SYNC -> ModuleGuideEntry(
            "Analog phase-locked loop frequency multiplier, sub-octave divider, and raw XOR/PFD ring-mod comparator.",
            "Feed any pitch/audio into SIG IN and raise MULT (1×..16×) while lowering LAG for wild tracking glissandos.",
            "Blend VCO, SUB /2, and COMP outputs for screaming, glitchy analog synth-guitar harmony tracking!",
        )
        ModuleKind.PHS_VC -> ModuleGuideEntry(
            "DC-coupled 4/6/8-stage voltage-controlled phaser that processes both stereo audio and slow control voltages.",
            "Turn LFO DEPTH down to 0% to sweep notches purely with an envelope or joystick via FREQ CV.",
            "Set 8 STAGES and negative feedback for deep liquid swooshes on DRON·3 or vintage drum loops.",
        )
        ModuleKind.JOY_AXIS -> ModuleGuideEntry(
            "2D vector joystick generator with 4-quadrant North/South/East/West unipolar outs, Radial distance, and Motion Loop.",
            "Drag the 2D pad live; tap REC while drawing a figure-8, then tap REC again to auto-loop your gesture forever!",
            "Patch N/S/E/W to 4 different voice volumes or filter cutoffs to smoothly vector-morph across 4 timbres.",
        )
        ModuleKind.ALIS_OSC -> ModuleGuideEntry(
            "Variable-clock lo-fi digital oscillator with 2–12 bit DAC quantization, Alias, 3-Note Chord, Wavetable, and Digital Noise.",
            "Lower SR (DAC clock) to introduce crunchy retro aliasing sidebands; sweep MORPH to change chord inversions.",
            "Patch JOY·1 RADIAL into SR CV so moving the joystick tears the oscillator into crunchy 8-bit shimmer.",
        )
        ModuleKind.WOBL_LFO -> ModuleGuideEntry(
            "Physics-inspired modulation generator featuring Twang Spring, Double Pendulum, Stepped Chaos, and Phased Twin.",
            "Pick a physics model with the top button (Hold A for list) and raise MOD to inject chaotic energy.",
            "Patch OUT and PHASED to two filter cutoffs and use TRIG to fire percussive pings on every swing peak!",
        )
        ModuleKind.SLOP_2 -> ModuleGuideEntry(
            "Dual independent-CV Rise/Fall slope generator with End-of-Rise, End-of-Cycle, Sum, Analog OR Max, and Diff outs.",
            "Use each half as an AR envelope, cycling LFO, or sub-audio VCO with CV over both Rise and Fall times.",
            "Patch OR MAX to filter cutoff while both sides cycle at prime-ratio speeds for endlessly evolving motion.",
        )
        ModuleKind.MTX_3 -> ModuleGuideEntry(
            "3×3 bipolar matrix mixer allowing every input (1–3) to feed every output (1–3) with positive or inverted gain.",
            "Center (50%) = silent; right = positive mix; left = phase-inverted mix. Incredible for feedback patching!",
            "Route FX outputs back into their own inputs through MTX·3 to build tameable, playable feedback networks.",
        )
        ModuleKind.SHFT_4 -> ModuleGuideEntry(
            "4-stage analog shift register that passes incoming CV down stages 1 → 2 → 3 → 4 on each clock pulse.",
            "Patch a melody into CV IN and a clock into CLK. Every beat shifts the previous note down to the next voice!",
            "Send STG 1/2/3 to three VCOs or voices for instant 3-part Baroque musical canons and cascading arpeggios.",
        )
        ModuleKind.BRST_1 -> ModuleGuideEntry(
            "Bouncing-ball trigger burst and ratchet generator with accelerating/decelerating speed, probability, and decay env.",
            "Trigger TRIG (or tap BURST!) to fire 1–16 rapid ratchets. Turn ACCEL right for a bouncing-ball speedup.",
            "Patch BURST into a hi-hat or BONG·2 and ENV into its pitch/filter for hypnotic IDM drum rolls.",
        )
        ModuleKind.COMB_1 -> ModuleGuideEntry(
            "1V/oct pitch-tracked Karplus-Strong comb resonator that turns any click, drum, or noise burst into tuned strings.",
            "Ping IN with short triggers or drums, track pitch via V/OCT, and sweep FDBK (+even harmonics / -hollow pipe).",
            "Patch BRST·1 into IN and a sequencer into V/OCT for sparkling, metallic physical-modeled arpeggios.",
        )
        ModuleKind.CRSH_1 -> ModuleGuideEntry(
            "External-clockable sample-rate decimator and 1–12 bit amplitude crusher with dry/wet mix.",
            "Drop SR and BIT for crunchy vintage sampler grit, or patch a tuned VCO into CLK IN for pitched alias-ring!",
            "Patch a high-pitched VCO into CLK IN while feeding drums into IN for pitched lo-fi chiptune percussion.",
        )
        ModuleKind.TUN_1 -> ModuleGuideEntry(
            "Sub-cent chromatic pitch tuner with visual flat/sharp needle plus a pure A440 / C4 calibration reference sine.",
            "Patch any VCO into IN (THRU passes audio onward) to read exact note & cents, or use REF SIN to tune by ear.",
            "Tip: double-tap any VCO FREQ dial or use EDIT -> Auto-Tune for instant concert A4=440 Hz calibration.",
        )
        ModuleKind.VCF_SEM -> ModuleGuideEntry(
            "Creamy 12dB/oct 2-pole filter that morphs continuously from Low-Pass through deep Notch to High-Pass, plus BP out.",
            "Keep MORPH centered for sweeping phaser-like Notch effects, or modulate MORPH CV with an LFO.",
            "Sounds gorgeous on chords and paraphonic drones where 24dB ladders feel too dark.",
        )
        ModuleKind.VCF_DIO -> ModuleGuideEntry(
            "Asymmetric 18dB/oct diode ladder filter engineered for liquid, rubbery acid squelch and snappy accents.",
            "Push RESO past 65% and send an accent pulse into ACCENT for classic snarling bassline peaks.",
            "Pair with DUAL·8 (Row A -> VCO pitch, Row B -> CV, TR2 -> ACCENT) for instant acid basslines.",
        )
        ModuleKind.VOX_PLUK -> ModuleGuideEntry(
            "Complete physical-modeled plucked & bowed string voice with Pick, Mallet, Bow, and Noise exciters.",
            "Patch pitch to V/O and triggers to TRG. Sweep POS (bridge twang ↔ neck warmth) and DAMP for sustain.",
            "Switch EXC to BOW and modulate ACC/DMP with a slow LFO for haunting cello and hurdy-gurdy drones.",
        )
        ModuleKind.VOX_ACID -> ModuleGuideEntry(
            "All-in-one squelchy acid bassline voice combining Saw/Square core, Slide, 18dB diode filter, decay env, and overdrive.",
            "Patch V/O + GATE and dial CUT, RESO, ENV, and DRV. Send triggers to ACC for screaming accented notes.",
            "Feed DUAL·8 TR1 -> GAT and TR2 -> ACC for effortless, authentic 303-style acid patterns.",
        )
        ModuleKind.VOX_BELL -> ModuleGuideEntry(
            "All-in-one 2-operator thru-zero FM bell & West Coast percussion voice with harmonic ratios and wavefolder.",
            "Pick an FM ratio (Hold A on RATIO button for 2.76 Bell, 5.4 Clang, etc.) and ping TRG for glassy chimes.",
            "Sweep FOLD and IDEC with a slow LFO or macro knob to morph from soft Rhodes keys into metallic gongs.",
        )
        ModuleKind.VOX_DRON -> ModuleGuideEntry(
            "Paraphonic 4-oscillator chord & drone swarm voice with 8 chord voicings, pitch drift, filter, and stereo chorus.",
            "Plays continuously when GAT is unpatched (or gates cleanly when patched). Pick a CHORD and sweep CUT/DET.",
            "Patch PROG·4 ROOT -> V/O and QUAD·L -> CUT CV for huge, self-playing cinematic stereo pads.",
        )
        ModuleKind.VOX_FORM -> ModuleGuideEntry(
            "All-in-one vocal formant & phase-distortion synth voice that morphs smoothly through A – E – I – O – U vowels.",
            "Sweep VOWEL manually or patch an LFO/WOBL·1 into VOW CV; SHIFT changes throat size from bass to soprano.",
            "Add a touch of BRTH noise and send into REV·1 Space mode for ethereal synthetic choirs.",
        )
        ModuleKind.VOX_CHIP -> ModuleGuideEntry(
            "Lo-fi retro game-chip voice with 12.5%/25%/50% pulse + 4-bit triangle waves and a built-in hardware fast arpeggio.",
            "Hold A on WAVE or ARP to pick retro chord arpeggios; dial SPD (12–64 Hz) and VIB for authentic tracker leads.",
            "Modulate ARP CV from a slow sequencer to switch chord qualities mid-phrase automatically!",
        )
        ModuleKind.DRM_POPK -> ModuleGuideEntry(
            "Vintage rhythm-box percussive trio: woody bridged-T Kick, analog resonant Bongo, and damped twin-T Clave.",
            "Trigger KCK, BNG, and CLV independently; take the summed MIX or separate KICK and PERC outputs.",
            "Patch GRID·8 T1/T4/T6 into KCK/BNG/CLV and crank PNCH for punchy late-70s electro-pop grooves.",
        )
        ModuleKind.DRM_MTL78 -> ModuleGuideEntry(
            "Vintage metallic percussion trio: 6-oscillator Schmitt Hi-Hat, double-shake Tambourine, and ratcheted Guiro scraper.",
            "Trigger HAT, TMB, and GUI independently. Adjust GSPD and GLEN to sculpt the signature guiro ratchet scrape!",
            "Modulate DEC CV with a sequencer or S&H so hi-hats alternate naturally between tight closed and open hits.",
        )
        ModuleKind.DRM_MINIP -> ModuleGuideEntry(
            "1960s lounge rhythm-box quad voice: deep BD, papery Brush Snare, vibrato-rattled Quijada jawbone, and Brushed Cymbal.",
            "Patch up to 4 triggers into BD, SD, QJ, and CYM; turn AGE up for dusty, warm vintage lounge saturation.",
            "Trigger QJ (Quijada) on sparse off-beats and run MIX through DLY·1 for surreal library-music rhythms.",
        )
        ModuleKind.DRM_ZAP -> ModuleGuideEntry(
            "Classic 1970s analog pitch-sweep syndrum with bipolar sweep depth, Exponential/Linear/Bounce curves, and strike snap.",
            "Push SWP right for classic downward laser toms, or left for rising sci-fi zaps; try BOUNCE curve for disco fills!",
            "Patch a pitch sequence into V/O so your syndrum plays melodic rubbery basslines.",
        )
        ModuleKind.DRM_CLNG -> ModuleGuideEntry(
            "3-operator cross-FM industrial metallic clang, pipe hit, and anvil percussion voice with grit overdrive.",
            "Raise MTL and CHS for harsh, dissonant sheet-metal hits, or keep MTL low for tuned tubular bells.",
            "Great fed into COMB·1 or REV·1 Spring for massive industrial warehouses and polyrhythmic metallic accents.",
        )
        ModuleKind.DRM_BONG -> ModuleGuideEntry(
            "Dual West Coast vactrol-ringing bongo & timbale voice with woody FM overtones and organic opto-decay tail.",
            "Trigger LO and HI independently (both track 1V/oct pitch via LVO/HVO!) and dial VACT for singing wooden ring.",
            "Patch a clocked S&H into LVO and HVO for endlessly talking, expressive hand-drum conversations.",
        )
        ModuleKind.SEQ_DUAL8 -> ModuleGuideEntry(
            "Classic dual-row 8-step analog lane sequencer with Row A/B knobs, 8 three-way toggle switches (▲1 / — / ▼2), live FIRST/LAST loop brackets, 1V/2V/4V/QNT range, Gate Width, Skip Off, and direct CV ADDRESS.",
            "Open WIDE Studio Mode (352 px) for all 16 rotary knobs (A1–A8, B1–B8), 8 three-way switches, AND a dedicated Row B transport strip (LINK / INDEP) with independent CLK B, RST B, FIRST B, LAST B, DIR B, RANGE B, GLIDE B & BPM B!",
            "Flip Row B to INDEP with a 5-step bracket (F:1 L:5) against Row A's 8 steps for hypnotic polymetric bass & filter counter-melodies!",
        )
        ModuleKind.SEQ_GRID8 -> ModuleGuideEntry(
            "8-channel × 16-step polyrhythmic trigger matrix with live mutes, independent polymeter lengths (1–16), and Rotate/Fill.",
            "Tap grid pads to toggle triggers, 1-8/9-16 to flip pages, left 1-8 chips to Mute, and right length chips for polymeters.",
            "Set CH3 to length 12 and CH4 to length 7 against a 16-step kick for interlocking grooves that evolve for bars!",
        )
        ModuleKind.SEQ_CART4 -> ModuleGuideEntry(
            "4×4 Cartesian X/Y pitch matrix stepped independently on its X and Y axes with Wrap, Snake, Ping-Pong, and Random modes.",
            "Patch two different clock divisions (e.g. POLY·6 1× and /3) into XCK and YCK; Hold A on any cell to pick its exact note.",
            "Use XY CV out to modulate filter cutoff so moving across the 4×4 note grid automatically opens the timbre.",
        )
        ModuleKind.SEQ_TURG1 -> ModuleGuideEntry(
            "Probabilistic looping shift-register melody machine with live 8-LED bit display and built-in scale quantizer.",
            "Turn LOCK fully right (100%) to lock a catchy loop, center (50%) for fresh random notes, or left (0%) for a 2× inverted loop!",
            "Dial LOCK to ~85% so a favorite 8-step melody gently mutates one note every few bars.",
        )
        ModuleKind.CLK_POLY6 -> ModuleGuideEntry(
            "6-channel polyphonic tempo & phase matrix with /8..×8 ratios, live mutes, odd/even Phase syncopation, and MOD actions.",
            "Hold A / right-click any channel ratio to pick /8..×8. Patch a trigger into MOD to Rotate ratios or toggle Half-Time live!",
            "Turn PHS slightly up to slip odd channels off-grid, and send an accent pulse to MOD to rotate rhythms every bar.",
        )
        ModuleKind.CV_PROG4 -> ModuleGuideEntry(
            "4-bar harmonic chord progression sequencer outputting simultaneous Root, 3rd, 5th, and 7th 1V/oct pitches plus a Bar trig.",
            "Hold A / right-click each Bar's Note and Chord Quality (MAJ/MIN/7/MAJ7/SUS4/DIM) and set clocks-per-bar via DIV.",
            "Patch ROOT -> CHRD·3 KEY (or ADD·P) to transpose your whole rack harmoniously across a 4-bar song structure!",
        )
        ModuleKind.CV_CHRD3 -> ModuleGuideEntry(
            "Diatonic 3-voice scale harmonizer that turns any single 1V/oct melody into musical Root + Harmony 1 + Harmony 2 voicings.",
            "Pick Scale, Key, and Voicing (Close, Open, Drop-2, Sus, Power) or modulate VOI/KEY live with CV!",
            "Feed CART·4 or SEQ·8 into V/O and send RT/H1/H2 to three voices (e.g. PLUK·1, BELL·2, VCO·1) for instant polyphony.",
        )
        ModuleKind.SEQ_MARK1 -> ModuleGuideEntry(
            "Melodic gravity & Markov chain note walker that composes musical phrases anchored around your key's Root and Fifth.",
            "Raise GRV to pull melodies home to the root/5th; raise LEAP for wide arpeggios or keep low for lyrical stepwise motion.",
            "Patch ACC out to a filter envelope or voice accent — MARK·1 fires accents automatically on big melodic leaps!",
        )
        ModuleKind.CLK_SWNG4 -> ModuleGuideEntry(
            "Master groove clock outputting Straight, Swung (50–72%), Triplet, and Accent pulses with organic Humanize jitter.",
            "Dial SWG to push odd 16th notes into a lazy shuffle; add subtle HUM for human feel and pick ACC interval (/2../8).",
            "Clock straight basslines from MAIN while driving hats and GRID·8 from SWNG for effortless pocket groove.",
        )
        ModuleKind.MOD_QUADL -> ModuleGuideEntry(
            "Quad phase-locked LFO bank with Free Spread, true 90° Quadrature, continuous Phase Fan, and Clock Divide modes.",
            "Pick Mode, Waveform (Sin/Tri/Saw/Sqr), and ±5V/0–10V polarity. Patch L1–L4 to animate 4 parameters in harmony.",
            "In QUAD90 mode, patch L1–L4 into MIX·4 PAN 1–4 or 4 filter cutoffs for hypnotic circling spatial movement.",
        )
        ModuleKind.MOD_CURV8 -> ModuleGuideEntry(
            "8-stage drawable motion & automation curve sequencer morphing from stepped voltage bars to silky spline sweeps.",
            "Click & drag smoothly across all 8 bars to draw any automation shape! Dial SMTH for stepped ↔ smooth spline.",
            "Use 1-SH mode triggered by a bar pulse to draw bespoke multi-bar filter risers and dramatic breakdown sweeps.",
        )
        ModuleKind.CV_SH2 -> ModuleGuideEntry(
            "Dedicated dual Sample & Hold and Track & Hold processor with per-channel portamento slew and live ±5V meters.",
            "Patch any CV to INA/INB (unpatched normals to white noise!) and clock T.A/T.B. Toggle S&H (edge) vs T&H (gate).",
            "Patch CHAO·1 X -> INB and a rhythmic gate -> T.B in Track & Hold mode to freeze organic chaos on every beat!",
        )
        ModuleKind.OSC_FDIV2 -> ModuleGuideEntry(
            "Dual voltage-controlled frequency divider & undertone generator working at both audio rate and clock rate (/1../16).",
            "Patch a VCO into INA (INB normals to INA!), sweep DIV A/B or modulate CVA/CVB for crunchy sub-octaves & undertone chords.",
            "Switch to UNDERTONE for warm sub-saw basslines, or patch ALU·8 DAC -> CVA so sub-harmonics jump rhythmically!",
        )
        ModuleKind.CV_ALU8 -> ModuleGuideEntry(
            "Patchable analog & 8-bit computer combining a comparator, shift register, and 6-mode bitwise ALU (Rungler/XOR/AND/ADD/DIFF/SHFT).",
            "Feed two LFOs or CVs into INA & INB and clock CLK. Tap OP to pick Rungler chaotic loops or bitwise logic math!",
            "Patch DAC -> QNT·2 for generative bit-computer melodies while using A>B and CRY gates to trigger drums.",
        )
        ModuleKind.FX_RAIN8 -> ModuleGuideEntry(
            "8-tap rhythmic stereo multi-tap delay with feedback pitch shifter (-12..+12 st), tilt filter, tuned Comb mode, and Freeze.",
            "Pick a tap rhythm (Even, Euclid, Bounce, Accel, Decel, Ping-Pong), tap count (2–8), and sync to CLK or free TIME.",
            "Dial PTCH to +7 st (fifth) or +12 st (octave) with EUCLID taps for cascading harmonic delay waterfalls!",
        )
        ModuleKind.FX_CLUD1 -> ModuleGuideEntry(
            "Fully voltage-controlled stereo shimmer & freeze cloud reverb with dedicated CV jacks for Size, Decay, Shimmer, and Freeze.",
            "Patch any voice into INL/INR, raise SHIM for +1 octave angelic tails, and hit FREEZE (or gate FRZ) to hold pads forever.",
            "Modulate SZ.C and SH.C with CHAO·1 or QUAD·L so the acoustic room breathes and blooms organically around your notes.",
        )
        ModuleKind.FX_GRAN1 -> ModuleGuideEntry(
            "Live stereo granular micro-looper capturing a rolling 2-second buffer into 8 overlapping Hann-windowed stereo grains.",
            "Hit FREEZE (or gate FRZ) to lock any passing phrase, then scrub POS, SIZE, DENS, and PTCH (-12..+12 st) live!",
            "Feed PLUK·1 or MIC·1 into GRAN·1 with PTCH at +12 st and modulate POS with a slow LFO for crystalline ambient clouds.",
        )
        ModuleKind.VOX_RESO3 -> ModuleGuideEntry(
            "Sympathetic physical modal resonator turning any trigger, drum hit, or audio burst into struck bars, bells, or stereo strings.",
            "Ping EXC with short triggers (or feed drums/noise!), track 1V/oct via V/O, and sweep STRC from warm wood to glassy bells.",
            "Route ODD L and EVEN R directly to stereo RAIN·8 or CLUD·1 for jaw-dropping physical-modeled stereo ambience.",
        )
        ModuleKind.MOD_CHAO1 -> ModuleGuideEntry(
            "3D strange attractor chaos generator computing Lorenz, Rössler, and Halvorsen orbits with X/Y/Z CV and Lobe-Flip trigger outs.",
            "Pick an attractor model, set SPD from glacial evolution to wild audio-rate chaos, and watch the live butterfly scope!",
            "Patch X, Y, and Z to three unrelated parameters (cutoff, reverb size, grain pos) for living music that never repeats.",
        )
        ModuleKind.FX_TAPE3 -> ModuleGuideEntry(
            "Lush stereo ensemble chorus and VHS tape wobble processor featuring Dimension, 3-phase String Ensemble, and VHS Tape modes.",
            "Dial RATE & DPTH for wide stereo swirl, WOBL for nostalgic tape wow & flutter, and WARM for cozy magnetic saturation.",
            "Drop TAPE·3 in ENSEMB mode after any dry VCO or CHIP·4 lead for instant widescreen vintage string-machine sheen.",
        )
        ModuleKind.PLAY_DSK4 -> ModuleGuideEntry(
            "Compact 4-channel bridge feeding the dedicated 16-Channel Mixing Desk (press DESK or F4) plus stereo Aux A & B Sends.",
            "Tap the bank button to pick CH 1–4, 5–8, 9–12, 13–16, or AUX RET. Strips auto-label from whatever module you patch in!",
            "Use a second DSK·4 in AUX RET mode: patch SAL/SAR -> CLUD·1 -> RAL/RAR for shared console reverb sends across all 16 strips!",
        )
        ModuleKind.ENV_FUNC4 -> ModuleGuideEntry(
            "Legendary 4-channel analog function computer: two cycling/triggered/slew function generators + two DC/CV attenuverters + SUM/INV/OR.",
            "Patch triggers to TR1/TR4 (or audio/CV to SG1/SG4 for slew limiting!), mix all 4 channels via ATN1–4 into SUM, INV, and OR.",
            "Patch EOR -> TR4 and EOC -> TR1 for interlocking polyrhythmic LFOs, or use Ch2 (+10V norm) as a master macro offset!",
        )
        ModuleKind.ENV_MSEG1 -> ModuleGuideEntry(
            "Expressive 6-stage DAHDSR envelope (Delay, Attack, Hold, Decay, Sustain, Release) with 1-Shot, Loop, and Bouncing-Ball modes.",
            "Switch MODE to BOUNCE and ping GAT for accelerating gravity-ball envelopes; modulate SPD CV for dynamic polyrhythms.",
            "Patch MSEG·1 in BOUNCE mode into a LPG·2 or VCA·4 CV to turn a single trigger into organic ping-pong percussive phrases!",
        )
        ModuleKind.MOD_VCA4 -> ModuleGuideEntry(
            "Quad cascading VCA and active 4-channel mixer with continuous Linear-to-Exponential response curve.",
            "Patch audio/CV to I1–I4 and envelopes/LFOs to C1–C4. Take individual O1–O3 outs or the summed cascading MIX at O4.",
            "Turn LIN↔EXP left for clean CV modulation scaling, or right for punchy, percussive audio volume shaping.",
        )
        ModuleKind.FX_DYN2 -> ModuleGuideEntry(
            "Stereo sidechain bus compressor with live Gain Reduction meter, 1-knob DJ LP↔HP sweep filter, and 3-band instant Isolator kills.",
            "Patch your mix into INL/INR and a kick trigger/audio into KEY for classic pumping sidechain ducking!",
            "Perform live breakdowns with the big center DJ LP↔HP dial and KILL LO / KILL MD / KILL HI buttons!",
        )
        ModuleKind.OSC_WAVE1 -> ModuleGuideEntry(
            "Morphing 8-bank wavetable & spectral oscillator (Analog, Organ, Glass, Vocal, Brass, Bell, Metal, Chip) with wavefolder & sub.",
            "Tap BANK (or Hold A to pick) and sweep MRPH live or via MRP CV; crank FOLD for rich harmonically folded timbres.",
            "Patch a slow LFO into MRP and stepped S&H into BNK so every note morphs smoothly across entirely different spectral worlds!",
        )
        ModuleKind.OSC_HARM8 -> ModuleGuideEntry(
            "8-harmonic additive drawbar oscillator with live interactive drawbars (1H–8H), Spectral Tilt, Odd/Even crossfade, and Detune.",
            "Drag across the 8 drawbars to sculpt organ tones, hollow clarinets, or glassy bells; modulate TLT and O/E with CV!",
            "Patch ALL OUT and EVN OUT to Left and Right channels (or a stereo delay) for huge harmonic stereo separation.",
        )
        ModuleKind.FX_VOC8 -> ModuleGuideEntry(
            "8-band analog filter-bank vocoder with live 8-band spectrum analyzer, ±1 oct Formant Shift, Sibilance bypass, and Odd/Even stereo outs.",
            "Patch speech (MIC·1) or drums (POP·K/MINIP) into MOD, and a rich chord or saw (DRON·3/HARM·8) into CAR!",
            "Sweep SHFT up/down to transform talking synths from deep giant robots into bright crystalline choirs.",
        )
        ModuleKind.FX_DRIV1 -> ModuleGuideEntry(
            "Multi-stage stereo analog saturator with Tape, Asymmetric Triode Tube, Octave Fuzz, and Wave-Fold circuits plus Tilt EQ & Mix.",
            "Pick a CIRCUIT, dial DRIV and asymmetric BIAS for warm even harmonics, and balance lows vs highs with TILT.",
            "Use lower MIX (~35%) in TUBE or FUZZ mode for thick parallel saturation that preserves punchy drum transients!",
        )
        ModuleKind.FX_FLNG1 -> ModuleGuideEntry(
            "Through-Zero stereo BBD flanger & 6-stage endless-rising/falling Shepard Barberpole phaser with bipolar +/- feedback.",
            "Try TZ-FLNG for deep tape-style zero-crossing cancellation, or BARB UP / BARB DN for hypnotic infinite rising/falling sweeps!",
            "Sweep FDBK left of center for hollow negative-comb resonance, or right for soaring metallic jet sweeps.",
        )
        ModuleKind.DRM_BRK8 -> ModuleGuideEntry(
            "16-slice breakbeat chopper with 5 procedurally baked 1969 studio break kits (room glue + bus comp) plus live 1-bar resampling.",
            "Pick a KIT (or LIVE IN + patch CAP to resample your own rack!), chop via SLC CV, repitch via V/O, and fire STUT jungle rolls!",
            "Patch TURG·1 or OCTA·8 STEP CV into SLC and an occasional gate into STT for instant chopped jungle & IDM breakbeats.",
        )
        ModuleKind.MOD_OCTA8 -> ModuleGuideEntry(
            "8-channel master clock-synced modulation hub with 6 instant bank modes (PolyLFO, Gates, Step CV, Envelopes, Shift-8, Hybrid).",
            "Pick a BANK and globally sculpt all 8 outputs (M1–M8) with RATE, SHP, LVL, SPRD, and JITT — or clock from external CLK.",
            "Expand any module's CV Wing (L2+B) and patch M1–M8 straight into its un-CV'd knobs to bring an entire voice to life!",
        )
        ModuleKind.CV_TOOL6 -> ModuleGuideEntry(
            "6-in-1 zero-menu analog utility toolbox: Inverter + Full-Wave Rectifier, 2-Ch Bipolar Mixer/Offset, Rise/Fall Edge Triggers, Analog OR Max, Slew, and White Noise.",
            "Use EDG.I -> RISE/FALL to extract triggers from any LFO; use INV/RECT to fold modulation; grab NOIS anytime for percussion.",
            "Great compact space-saver when you need quick utility glue without spending 4 separate skiff slots.",
        )
        ModuleKind.OSC_PD1 -> ModuleGuideEntry(
            "Classic digital Phase-Distortion & Resonant Windowed oscillator with dual detunable lines, Ring mode, and built-in DCW envelope.",
            "Pick RES SAW / RES TRI / RES TRP and ping TRG (or sweep DST CV) for biting glassy resonant filter sweeps with zero filter!",
            "Detune L2.T by +7 semitones and toggle RNG for iconic retro-digital metallic basslines and crystalline bells.",
        )
        ModuleKind.OSC_PHAS2 -> ModuleGuideEntry(
            "Dual Thru-Zero Linear Phase-Modulation (TZPM) complex oscillator with Cross-Sync, Mod-Index VCA, and 5-stage morphing Wave-Bus.",
            "Crank TZPM for razor-sharp metallic harmonics that stay rock-solid in tune, and sweep BUS across SYM → FOLD → PWM → RING → AM!",
            "Patch a snappy envelope into IDX and a slow LFO into BUS for aggressive modern industrial leads and neurobass.",
        )
        // Wave 10 (v1.1.0)
        ModuleKind.SEQ_STAG8 -> ModuleGuideEntry(
            "8-Stage pulse-count performance sequencer: each stage sets Pitch, Pulse Count (1–8), and Gate Mode (1ST, ALL, HOLD, REST, RATCH, SLIDE).",
            "Give stage 1 three pulses on HOLD and stage 4 two pulses on RATCH for instant rubbery polyrhythmic basslines! Open WIDE mode to see all 8 stages at once.",
            "Patch EOS into a clock divider or transpose source to evolve melodies every cycle.",
        )
        ModuleKind.SEQ_DICE1 -> ModuleGuideEntry(
            "Stochastic Rhythm + Melody Dice engine with independent Rhythm Lock and Melody Lock switches plus 7 weighted scale-degree dice sliders.",
            "Roll until a groove hooks you, tap LOCK RHY to freeze the rhythm while melody mutates — or lock melody and reshuffle the beat! Try WIDE mode for the full 7-slider mixer.",
            "Patch a slow clock divider into REROLL so unlocked patterns refresh every 4 or 8 bars.",
        )
        ModuleKind.OSC_QVCO4 -> ModuleGuideEntry(
            "Quad calibrated PolyBLEP VCO with 4 independent 1V/Oct inputs (normalled from V/O 1), 4 individual outs, warm MIX bus, and INDEP/UNISON/CHORD/OCTAVE modes.",
            "Patch VOIC·4 V1–V4 straight into V/O 1–4 in INDEP mode for instant 4-voice polyphony, or flip to UNISON/CHORD and sweep SPREAD!",
            "Use CV Expander on DRFT and PW for lush vintage analog supersaw pads.",
        )
        ModuleKind.CV_VOIC4 -> ModuleGuideEntry(
            "4-Voice chord quantizer with 16 scales, 8 chord qualities, live Inversions, Close/Drop-2/Open/Wide voicings, Voice-Leading smoothness, and Strum.",
            "Patch any 1-lane sequencer into ROOT and wire V1–V4 into QVCO·4! Crank LEAD so chords glide smoothly without wild octave jumps, and dial STRUM for harp sweeps.",
            "Modulate INV CV with an LFO to animate chord voicings in real time while BASS LOCK anchors V1.",
        )
        ModuleKind.MOD_WOGL1 -> ModuleGuideEntry(
            "Audio-rate chaos randomizer emitting Stepped CV, Smooth wobbled CV, erratic Woggle VCO, Ring-Mod chaos, Burst trigs, and original Attractor Snap groove-freeze.",
            "Dial CHAOS and INFLUENCE until a wild pattern emerges, then flip SNAP to 8 or 16 (or gate SNAP TRG) to freeze the chaotic orbit into a tight looping riff!",
            "Patch STEP to pitch, SMTH to filter cutoff, and BURST to percussion for instant self-generating West Coast textures.",
        )
        ModuleKind.VOX_CENT3 -> ModuleGuideEntry(
            "3-Voice phase-locked harmonic centroid additive synth with 8 chord intervals, Gaussian partial Centroid/Flux shaping, A-E-I-O-U Vowel Tilt, and Spectral Freeze.",
            "Sweep CENTROID and TILT for talking choir pads and organ bells; tap FREEZE (or gate FRZ) to lock a spectral timbre while notes keep playing!",
            "Leave GATE unpatched for lush harmonic drones, or patch a sequencer into V/O + GATE for expressive plucked bell chords.",
        )
        ModuleKind.PLAY_ESP1 -> ModuleGuideEntry(
            "External Signal Processor & real-time Pitch-to-CV extractor: +36 dB analog preamp, swept bandpass, envelope follower, gate extractor, and 1V/Oct pitch tracker.",
            "Patch MIC·1, guitar, vocals, or any synth bus into IN (unpatched listens to live mic) to drive filters with ENV, fire drums with TRIG, and track melodies via PITCH!",
            "Toggle QNT to snap extracted pitch to semitones, and tune LO/HI CUT around the fundamental for rock-solid pitch tracking.",
        )
        ModuleKind.FX_LOOP4 -> ModuleGuideEntry(
            "4-Track sound-on-sound micro-cassette looper with independent varispeed (±1 oct), reverse, stereo pan, dub feedback decay, and cassette wow/flutter.",
            "Pick TRK 1–4, tap REC to overdub layers, flip REV or drop SPD to 0.5× for ghostly half-speed tape clouds! Open WIDE mode for all 4 spinning reels and faders side-by-side.",
            "Set DUB below 85% for evolving Frippertronics tape loops where old layers gently melt away as you record new ones.",
        )
        // Wave 11 (v1.2.0-dev)
        ModuleKind.CV_MRPH4 -> ModuleGuideEntry(
            "4-Corner Vector Scene Morph Pad: store 4 distinct 4-channel CV snapshots in NW, NE, SW, and SE corners and smoothly morph all 4 CV outputs in 2D!",
            "Tap NW/NE/SW/SE to edit each corner's 4 CV levels (or hit RND for instant contrast), then drag the 2D pad or modulate X/Y CV to morph entire patches at once! Open WIDE mode for a giant performance pad.",
            "Patch CV 1–4 into filter cutoff, wavefold, delay mix, and reverb decay — one finger sweep now transforms your entire song from intimate dry verse to massive washed-out chorus!",
        )
        ModuleKind.SEQ_PROB4 -> ModuleGuideEntry(
            "4-Lane CV + Gate Probability & Scene Sequencer: each bar's height simultaneously controls trigger probability AND quantized pitch, with 4 live performance scenes (S1–S4), ratchets, glide, and mutes!",
            "Pick a lane (L1–L4) and drag the 8 probability bars — or open WIDE Studio Mode (312 px) to sculpt all 4×8 lanes at once! Flip S1–S4 live (Normal, Sparse, Rotated+5th, Dense+Ratchet) or modulate SCN CV.",
            "Patch G1–G4 to drums/envelopes and C1–C4 to voices or filter CV so higher-probability hits naturally jump to brighter pitches!",
        )
        ModuleKind.VCF_OTA2 -> ModuleGuideEntry(
            "Dual 12/24 dB/oct vintage OTA low-pass filter with bass-compensated resonance, smooth linked 6 dB/oct pre-HPF, and Stereo, Dual-Spread, or Series 36 dB routing.",
            "Switch 24 dB for thick warm polysynth sweeps or 12 dB for airy shimmer; flip route to DUAL SPRD and crank SPRD for huge stereo filter width!",
            "Patch QVCO·4 MIX into IN L (normals to R), switch to DUAL SPRD, and raise HPF slightly to tighten sub-rumble while resonance sings lushly.",
        )
        ModuleKind.MOD_CP3 -> ModuleGuideEntry(
            "Overdriving 3-channel vintage discrete transistor mixer with asymmetric clipping saturation, phase-inverted feedback warmth, tone control, and simultaneous +OUT & −OUT jacks!",
            "Push CH 1–3 and DRV hot to glue oscillators or drums with classic even-harmonic asymmetric punch; dial FEED for resonant warm thickening.",
            "Patch two detuned VCOs + a sub into IN 1–3, crank DRV past 60% in ASYM CP3 mode, and send +OUT into OTA·2 or LAD·4 for monumental vintage mono bass!",
        )
        ModuleKind.MIDI_IN -> ModuleGuideEntry("Play a rack voice from a MIDI keyboard with pitch bend, pressure and two controller lanes.", "Connect MIDI in CONF. Channel 1 listens to the last held key, restoring the previous held note on release.", "Patch V/OCT to pitch, GATE to ENV and velocity to a VCA. CC A and B default to 1 and 74.")
        ModuleKind.MIDI_SYNC -> ModuleGuideEntry("Receive a MIDI transport or drive external gear with a 24-pulse clock.", "Receive 24 PPQN MIDI, divide it, or enable SEND for an internal clock. RUN and RST accept gates.", "For external sync leave SEND off. Patch CLK and RST to sequencers. Enable just one clock sender.")
        ModuleKind.MIDI_SEND -> ModuleGuideEntry("Send a note, velocity and four independent MIDI controller streams to an external instrument.", "Convert pitch and gate to one MIDI voice. Route four voltages to selectable CC numbers.", "Choose a MIDI destination in CONF. Patch 0–10 V into A–D. Use PANIC to release held notes.")
        ModuleKind.FX_SAMPLE -> ModuleGuideEntry("Play a stereo sample forward or backward as a whole or as one of sixteen slices.", "Load a WAV in the take library. Patch a trigger and 1 V/oct pitch, or enable LOOP.", "Use the START and END window with SLICE for rhythmic cuts. Reverse playback with REV.")
        ModuleKind.MOD_MOVE -> ModuleGuideEntry("Capture four moving controls together and loop the gesture at a new speed.", "Arm REC and draw on the four dials or connect CV to record movement. Disarm to loop.", "Send a clock to RST for phrase sync. Change speed and reverse playback after recording.")
        ModuleKind.FX_GRAIN -> ModuleGuideEntry("Layer small, overlapping fragments of a sample to build a stereo texture.", "Load a WAV from the take library. Overlap windowed grains from the selected position.", "Sweep POS with MOVE and modulate pitch. SPRAY scatters starts, WIDTH spreads the cloud.")
        ModuleKind.CV_SCENE -> ModuleGuideEntry("Recall eight sets of macro positions and desk mutes with gates or CV.", "Trigger one of eight saved performance snapshots by voltage or advance with NEXT.", "Store snapshots in MACR first. SEL spans 0–10 V. TRIG fires the chosen slot.")
        ModuleKind.FX_IR -> ModuleGuideEntry("Use the start of a sample as a short filter impulse to color an audio signal.", "Load an impulse from the library for direct short FIR convolution. Use it for cabinet and resonant colors.", "Start with a short click or percussive WAV. LENGTH controls the first 1–512 taps.")
        ModuleKind.CV_CALC -> ModuleGuideEntry("Combine four inputs into a two-stage formula and output both polarities.", "Build (A op B) op (C op D). Choose add, subtract, multiply, divide, min, max or difference.", "Feed four modulation sources. JOIN combines the two terms. Trim GAIN and BIAS to fit a destination.")
        ModuleKind.OSC_RING2 -> ModuleGuideEntry(
            "Screaming dual ring-mod VCO pairing VCO 1 (Tri/Saw/PW/Noise) and VCO 2 (Saw/Sqr/Narrow/Ring) with switchable Analog 4Q or Digital XOR Ring-Mod, Cross-FM, and Hard Sync!",
            "Tune VCO 2 with T2 + OCT, flip RING between smooth 4Q and snarling XOR, and sweep BAL + X-MOD for aggressive metallic leads and roaring industrial bass.",
            "Patch RING·2 MIX straight into SK·20 IN (dual HP/LP resonant filter) and ESP·1 to complete the iconic screaming Japanese semi-modular trio!",
        )
        else -> ModuleGuideEntry(
            kind.fullName,
            "Patch inputs at top/middle and take outputs at the bottom. Hover or focus any control for live readouts.",
            "Press A on buttons to cycle modes, or Hold A / Right-Click for a full multi-value picker menu.",
        )
    }

    data class ControlCalloutMeta(
        val title: String,
        val desc: String,
        val groupKey: String,
    )

    /**
     * Authoritative mapping from any faceplate button (`KIND_BTN`, `sub`) to its real
     * `(title, desc, groupKey)` — derived directly from `RackSession.invokeButton` across all 108 modules.
     * Used by BOTH the Annotated Blueprint (`MODULE_GUIDE`) and status-bar focus descriptions so labels can NEVER drift!
     */
    fun buttonMeta(kind: ModuleKind, sub: Int): ControlCalloutMeta {
        fun p(paramIdx: Int, group: String = "p:$paramIdx"): ControlCalloutMeta {
            val (t, d) = ParamFormat.paramMeta(kind, paramIdx)
            return ControlCalloutMeta(t, d, group)
        }
        if (kind in livePanels) {
            if (sub == LOAD_WAV) return ControlCalloutMeta("Load WAV", "Choose 16- or 24-bit PCM audio.", "btn:$sub")
            return p(sub)
        }
        return when (kind) {
            ModuleKind.BUS_6       -> p(0)
            ModuleKind.VCO_COMPLEX -> p(2, "p:2")
            ModuleKind.VCF_SVF     -> p(3, "p:3")
            ModuleKind.ENV_FUNC    -> if (sub == 0) p(2) else p(4)
            ModuleKind.LFO_NOISE   -> p(2)
            ModuleKind.SEQ_8       -> if (sub in 10..17) ControlCalloutMeta("Step 1–8 Gates", "toggle trigger gate on/off per step", "seq8_gates") else p(1)
            ModuleKind.VCA_MIX     -> p(4)
            ModuleKind.KEYS_PAD    -> ControlCalloutMeta("Octave −/+", "shifts keyboard octave down or up (−2..+2 oct)", "keys_oct")
            ModuleKind.REC_WAV     -> if (sub == 0) p(0) else p(1)
            ModuleKind.VCO_TZFM    -> p(2, "p:2")
            ModuleKind.VCF_LADDER  -> p(3)
            ModuleKind.REV_SPRING  -> p(3)
            ModuleKind.CLK_LOGIC   -> p(2)
            ModuleKind.A151_SWITCH -> p(0)
            ModuleKind.A156_QUANT  -> if (sub == 0) p(0) else p(1)
            ModuleKind.ADD_PREC    -> when (sub) {
                0, 1 -> ControlCalloutMeta("Octave −/+", "transposes output in exact 1.000V octaves (−3..+3)", "addp_oct")
                in 2..5 -> ControlCalloutMeta("Ch 1–4 Sign (+/−)", "flips each input between add (+) and subtract (−)", "addp_sign")
                else -> p(0)
            }
            ModuleKind.SW_MULT     -> if (sub == 4) p(4) else ControlCalloutMeta("Ch 1–4 Switches", "mutes/unmutes each buffered output channel", "sm4_ch")
            ModuleKind.LFSR_REG    -> p(3)
            ModuleKind.CXO_DUAL    -> p(5)
            ModuleKind.LPG_DUAL    -> if (sub == 0) p(2) else p(5)
            ModuleKind.QAD_ENV     -> if (sub == 0) p(8) else p(9)
            ModuleKind.SCOP_CRT    -> if (sub == 0) p(2) else p(3)
            ModuleKind.MIC_ENV     -> p(4)
            ModuleKind.MIX_4       -> ControlCalloutMeta("Ch 1–4 Mutes", "silences individual stereo mixer channels", "mix4_mute")
            ModuleKind.NOIS_SH     -> p(3)
            ModuleKind.XFAD_2      -> p(2)
            ModuleKind.VCF_JUNE    -> if (sub == 0) p(3) else p(4)
            ModuleKind.PLL_SYNC    -> if (sub == 0) p(3) else p(4)
            ModuleKind.PHS_VC      -> p(3)
            ModuleKind.JOY_AXIS    -> if (sub == 0) p(2) else p(3)
            ModuleKind.ALIS_OSC    -> p(4)
            ModuleKind.WOBL_LFO    -> p(3)
            ModuleKind.SLOP_2      -> if (sub == 0) p(2) else p(5)
            ModuleKind.BRST_1      -> p(4)
            ModuleKind.TUN_1       -> p(0)
            ModuleKind.VOX_PLUK    -> p(5)
            ModuleKind.VOX_ACID    -> p(6)
            ModuleKind.VOX_BELL    -> p(1)
            ModuleKind.VOX_DRON    -> p(1)
            ModuleKind.VOX_CHIP    -> if (sub == 0) p(1) else p(2)
            ModuleKind.DRM_ZAP     -> p(5)
            ModuleKind.SEQ_DUAL8   -> when (sub) {
                0 -> p(1)
                1 -> p(2)
                2 -> p(3)
                3 -> p(29)
                4 -> p(30)
                5 -> p(32)
                6 -> p(33)
                7 -> p(34)
                20 -> p(35)
                21 -> p(36)
                22 -> p(43)
                23 -> p(44)
                24 -> p(37)
                25 -> p(38)
                26 -> p(39)
                27 -> p(40)
                else -> ControlCalloutMeta("3-Way Toggle Switches", "up = TRIG 1, center = OFF/SKIP, down = TRIG 2", "dual8_sw")
            }
            ModuleKind.SEQ_GRID8   -> when (sub) {
                0 -> p(18)
                1 -> p(19)
                2 -> ControlCalloutMeta("Rotate (+1 Step)", "shifts all 8 channel patterns forward by 1 step", "grid_rot")
                3 -> ControlCalloutMeta("Generate Fill", "loads a musical polyrhythmic pattern across rows", "grid_fil")
                4 -> ControlCalloutMeta("Clear Page", "erases triggers on the active step page", "grid_clr")
                in 20..27 -> ControlCalloutMeta("Ch 1–8 Mutes", "mutes or unmutes individual trigger lanes", "grid_mute")
                in 30..37 -> ControlCalloutMeta("Ch 1–8 Lengths", "cycles per-lane polymetric step length (4..16)", "grid_len")
                else -> ControlCalloutMeta("Trigger Pad Grid", "tap any cell to toggle channel trigger step on/off", "grid_pads")
            }
            ModuleKind.SEQ_CART4   -> when (sub) {
                0 -> p(16)
                1 -> p(17)
                2 -> ControlCalloutMeta("Randomize Matrix", "fills all 16 Cartesian cells with fresh scale notes", "cart_rnd")
                else -> ControlCalloutMeta("4×4 Pitch Matrix", "tap cells to step quantized pitch notes across X/Y", "cart_cells")
            }
            ModuleKind.SEQ_TURG1   -> if (sub == 0) p(1) else p(3)
            ModuleKind.CLK_POLY6   -> when (sub) {
                0 -> p(1)
                1 -> p(3)
                in 10..15 -> ControlCalloutMeta("Ch 1–6 Ratios", "cycles clock divide/multiply ratio per channel", "poly6_rat")
                else -> ControlCalloutMeta("Ch 1–6 Mutes", "mutes or unmutes individual clock channels", "poly6_mute")
            }
            ModuleKind.CV_PROG4    -> when (sub) {
                0 -> p(0)
                in 10..13 -> ControlCalloutMeta("Bar 1–4 Root", "cycles root note (C..B) for each progression bar", "prog4_root")
                else -> ControlCalloutMeta("Bar 1–4 Quality", "cycles chord type (Maj/Min/7th/Sus) per bar", "prog4_qual")
            }
            ModuleKind.CV_CHRD3    -> p(sub.coerceIn(0, 3))
            ModuleKind.SEQ_MARK1   -> if (sub == 0) p(3) else p(4)
            ModuleKind.CLK_SWNG4   -> if (sub == 0) p(1) else p(4)
            ModuleKind.MOD_QUADL   -> p(3 + sub.coerceIn(0, 2))
            ModuleKind.MOD_CURV8   -> p(2 + sub.coerceIn(0, 2))
            ModuleKind.CV_SH2      -> if (sub == 0) p(1) else p(3)
            ModuleKind.OSC_FDIV2   -> p(5)
            ModuleKind.CV_ALU8     -> p(0)
            ModuleKind.FX_RAIN8    -> when (sub) {
                0, in 10..15 -> p(5, "p:5")
                1, in 30..36 -> p(6, "p:6")
                else -> p(7, "p:7")
            }
            ModuleKind.FX_CLUD1    -> p(5)
            ModuleKind.FX_GRAN1    -> p(5)
            ModuleKind.VOX_RESO3   -> p(5)
            ModuleKind.MOD_CHAO1   -> p(3)
            ModuleKind.FX_TAPE3    -> p(5)
            ModuleKind.PLAY_DSK4   -> p(0)
            ModuleKind.ENV_FUNC4   -> if (sub == 0) p(3) else p(7)
            ModuleKind.ENV_MSEG1   -> p(6)
            ModuleKind.FX_DYN2     -> p(5 + sub.coerceIn(0, 2))
            ModuleKind.OSC_WAVE1   -> p(4)
            ModuleKind.FX_DRIV1    -> p(4)
            ModuleKind.FX_FLNG1    -> p(5)
            ModuleKind.DRM_BRK8    -> when (sub) {
                0, in 10..15 -> p(5, "p:5")
                1 -> p(6)
                else -> p(7)
            }
            ModuleKind.MOD_OCTA8   -> if (sub == 0) p(5) else p(6)
            ModuleKind.OSC_PD1     -> if (sub == 0) p(5) else p(6)
            ModuleKind.OSC_PHAS2   -> if (sub == 0) p(6) else p(7)
            // Wave 10 (v1.1.0)
            ModuleKind.SEQ_STAG8   -> when (sub) {
                0 -> p(24)
                1 -> p(26)
                2 -> p(27)
                3, in 20..27 -> ControlCalloutMeta("Stage Pulses (1–8)", "cycles how many clock pulses the stage holds", "stag_pulses")
                4, in 30..37 -> ControlCalloutMeta("Stage Gate Mode", "1ST, ALL, HOLD, REST, RATCH (3×), or SLIDE", "stag_mode")
                else -> ControlCalloutMeta("Stage 1–8 Bar", "tap any stage to select it for compact editing", "stag_sel")
            }
            ModuleKind.SEQ_DICE1   -> when (sub) {
                0 -> p(0)
                1 -> p(2)
                2 -> p(3)
                3 -> p(9)
                else -> p(8)
            }
            ModuleKind.OSC_QVCO4   -> if (sub == 0) p(1) else p(2)
            ModuleKind.CV_VOIC4    -> when (sub) {
                0 -> p(0); 1 -> p(1); 2 -> p(2); 3 -> p(3); 4 -> p(4); 5 -> p(8); else -> p(9)
            }
            ModuleKind.MOD_WOGL1   -> if (sub == 0) p(3) else p(7)
            ModuleKind.VOX_CENT3   -> if (sub == 0) p(4) else p(6)
            ModuleKind.PLAY_ESP1   -> p(8)
            ModuleKind.FX_LOOP4    -> when (sub) {
                0, in 10..13 -> p(0, "p:0")
                1 -> p(1)
                2 -> p(6)
                3 -> p(7)
                4 -> p(24)
                else -> ControlCalloutMeta("Track Reverse", "flips tape direction between forward & reverse", "loop_rev")
            }
            // Wave 11 (v1.2.0-dev)
            ModuleKind.CV_MRPH4    -> when (sub) {
                0 -> p(3)
                1, in 10..13 -> p(4, "p:4")
                else -> p(5)
            }
            ModuleKind.SEQ_PROB4   -> when (sub) {
                0 -> p(1)
                1, in 10..13 -> p(2, "p:2")
                2 -> p(3)
                3 -> p(5)
                4 -> p(15)
                5, in 30..33 -> p(4, "p:4")
                in 20..23 -> p(14, "p:14")
                else -> p(1)
            }
            ModuleKind.VCF_OTA2    -> if (sub == 0) p(3) else p(4)
            ModuleKind.MOD_CP3     -> p(6)
            ModuleKind.OSC_RING2   -> when (sub) {
                0 -> p(1); 1 -> p(4); 2 -> p(5); 3 -> p(6); else -> p(9)
            }
            else -> ControlCalloutMeta("${kind.title} Mode", kind.fullName, "btn:$sub")
        }
    }

    /**
     * Authoritative Blueprint control metadata for ANY rendered faceplate hit `(targetKind, sub)`.
     */
    fun controlMeta(kind: ModuleKind, targetKind: Int, sub: Int): ControlCalloutMeta = when (targetKind) {
        TargetId.KIND_DIAL -> {
            val (t, d) = ParamFormat.paramMeta(kind, sub)
            // Deduplicate multi-channel identical dial groups on high-param modules (e.g. MIX·4, MTX·3, QAD·4, EUCL·4, FFB·4)
            val grp = if (kind.numParams > 8 && kind != ModuleKind.PLAY_ESP1 && kind != ModuleKind.VOX_CENT3) {
                "d:${t.replace(Regex("\\d+"), "#")}"
            } else {
                "p:$sub"
            }
            ControlCalloutMeta(t, d, grp)
        }
        TargetId.KIND_BTN -> buttonMeta(kind, sub)
        TargetId.KIND_SEQ_STEP -> when (kind) {
            ModuleKind.SEQ_8     -> ControlCalloutMeta("Step 1–8 Pitch", "drag vertical pitch sliders for each of 8 steps", "seq8_pitch")
            ModuleKind.SEQ_DUAL8 -> if (sub < 8) {
                ControlCalloutMeta("Row A Pitch (1–8)", "drag step pitch sliders for Row A CV out", "dual8_rowA")
            } else {
                ControlCalloutMeta("Row B Pitch (1–8)", "drag step pitch sliders for Row B CV out", "dual8_rowB")
            }
            ModuleKind.MOD_CURV8 -> ControlCalloutMeta("Stage 1–8 Curve", "drag 8 vertical motion curve nodes (0–5V / ±5V)", "curv8_nodes")
            ModuleKind.OSC_HARM8 -> ControlCalloutMeta("Harmonic 1–8 Drawbars", "drag additive partial levels 1× through 8×", "harm8_bars")
            else -> ControlCalloutMeta("Step Sliders", "drag vertical step bars to sculpt sequence", "seq_steps")
        }
        TargetId.KIND_KEY -> when {
            kind == ModuleKind.JOY_AXIS -> ControlCalloutMeta("2D Vector Joystick", "drag X/Y stick to sweep N/S/E/W, Radial, X & Y outs", "joy_pad")
            kind == ModuleKind.CV_MRPH4 -> ControlCalloutMeta("4-Corner Morph Pad", "drag X/Y across NW/NE/SW/SE corners to morph all 4 CV outs", "mrph_pad")
            sub == 99 -> ControlCalloutMeta("2D X/Y Mod Pad", "drag X/Y pad to send dual continuous modulation CVs", "keys_xy")
            else -> ControlCalloutMeta("Touch Keyboard", "play chromatic 1V/oct notes + gate on touch/gamepad", "keys_kbd")
        }
        else -> ControlCalloutMeta(kind.title, kind.fullName, "other:$targetKind:$sub")
    }

    /** Wraps [text] cleanly onto lines of at most [maxChars] characters for the fixed-width 5x7 Cartridge font. */
    fun wrapText(text: String, maxChars: Int): List<String> {
        val lim = maxChars.coerceAtLeast(10)
        val out = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            var line = StringBuilder()
            for (word in paragraph.split(' ')) {
                if (word.isEmpty()) continue
                if (line.isEmpty()) {
                    line.append(word)
                } else if (line.length + 1 + word.length <= lim) {
                    line.append(' ').append(word)
                } else {
                    out += line.toString()
                    line = StringBuilder(word)
                }
            }
            if (line.isNotEmpty()) out += line.toString()
        }
        return out
    }
}
