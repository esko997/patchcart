package org.patchcart.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cartridgeui.Cart
import org.cartridgeui.CartTheme
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class CableVisibility { FULL, DIM, HIDE }
enum class ViewportMode { RACK, PERFORM, DESK, OVERVIEW }
enum class RackAlign(val label: String) { CENTER("CENTER"), LEFT("LEFT"), RIGHT("RIGHT") }
enum class TouchBarMode(val label: String) { AUTO("AUTO"), ON("ON"), OFF("OFF") }
enum class KnobLoupeMode(val label: String) { ON("ON"), TOUCH("TOUCH"), OFF("OFF") }
enum class HapticStrength(val label: String) { OFF("OFF"), SOFT("SOFT"), CRISP("CRISP"), STRONG("STRONG") }
enum class SplitViewMode(val label: String) { AUTO("AUTO"), ON("ON"), OFF("OFF") }
enum class MenuKind { NONE, ADD_MODULE, PATCHES, MODULE_EDIT, HELP, INFO, VALUE_PICKER, MODULE_JUMP, MODULE_GUIDE, WELCOME, PICK_MODULE_TO_EDIT }

/** The same visible actions in the same order for touch, gamepad and keyboard. */
internal enum class PatchTool(val target: Int, val label: String, val compact: String = label) {
    COPY(TargetId.MOD_MENU_PATCH_COPY, "COPY CODE", "COPY"),
    JSON(TargetId.MOD_MENU_PATCH_COPY_JSON, "COPY JSON", "JSON"),
    PASTE(TargetId.MOD_MENU_PATCH_PASTE, "PASTE"),
    SHARE(TargetId.MOD_MENU_PATCH_SHARE, "SHARE", "SHR"),
    FILE(TargetId.MOD_MENU_PATCH_IMPORT, "FILE");

    fun available(s: RackSession) = when (this) {
        COPY, JSON -> s.onCopyToClipboard != null
        PASTE -> s.onReadFromClipboard != null
        SHARE -> s.onSharePatch != null
        FILE -> s.onImportPatchRequested != null
    }
}

data class PerfPadBinding(
    val modId: Int,
    val paramIdx: Int,
    val label: String,
    val subLabel: String,
    val accentLane: Int,
    val momentary: Boolean = false,
)

/**
 * Target ID bit-packing (zero allocation per frame):
 * - kind bits [28..30]: 1=DIAL, 2=BTN, 3=JACK_IN, 4=JACK_OUT, 5=SEQ_STEP, 6=HEADER_ACTION, 7=KEY/PAD
 * - modId bits [12..27]
 * - subIdx bits [0..11]
 */
object TargetId {
    const val KIND_DIAL = 1
    const val KIND_BTN = 2
    const val KIND_JACK_IN = 3
    const val KIND_JACK_OUT = 4
    const val KIND_SEQ_STEP = 5
    const val KIND_HEADER = 6
    const val KIND_KEY = 7

    // Header / Footer / Module-Title target subIdx constants (when kind == KIND_HEADER)
    const val HDR_ADD = 100
    const val HDR_PATCH = 101
    const val HDR_EDIT = 102
    const val HDR_ZOOM = 103
    const val HDR_HELP = 104
    const val HDR_INFO = 105
    const val HDR_CABLES = 106
    const val HDR_UNDO = 107
    const val HDR_REDO = 108
    const val HDR_NEXT_SKIFF = 109
    const val HDR_MOD_TITLE = 110 // modId holds the target module ID!
    const val HDR_PERF = 111
    const val HDR_CANCEL_BIND = 112
    const val HDR_MUTE = 113
    const val HDR_MOD_BODY = 114
    const val HDR_MOD_UNFOLD = 115 // modId holds the folded module ID!
    const val HDR_DESK = 116
    const val HDR_TUTORIAL_SKIP = 117
    const val HDR_CANCEL_PATCH = 118
    const val HDR_LOCK = 119
    const val HDR_PAN_MODE = 120
    const val HDR_ORGANIZE = 121
    const val HDR_DECK_MUTE = 122
    const val HDR_TAB_BASE = 200 // + caseIndex

    // Performance Switchboard & Mixing Desk virtual module IDs
    const val MOD_MACRO_DIAL = 0xFE00 // KIND_DIAL, subIdx = 0..5
    const val MOD_MACRO_BIND = 0xFE01 // KIND_BTN, subIdx = 0..5 (bind), 10..15 (clear), 20..25 (invert)
    const val MOD_SCENE = 0xFE03
    const val MOD_PERF_PAD   = 0xFE02 // KIND_BTN, subIdx = 0..7
    const val MOD_DESK_DIAL  = 0xFE10 // KIND_DIAL, subIdx = ch*16 + paramIdx (ch 0..15, ch=16 Master)
    const val MOD_DESK_BTN   = 0xFE11 // KIND_BTN, subIdx = ch*16 + btnIdx (ch 0..15 M/S/LK, ch=16 REC/SAVE/+4/-4)

    // Menu item overlay targets (modId = 0xFF00..0xFF07, subIdx = row/tab index)
    const val MOD_MENU_ITEM = 0xFF00
    const val MOD_MENU_CAT  = 0xFF01
    const val MOD_MENU_CLOSE = 0xFF02
    const val MOD_MENU_DEST_CASE = 0xFF03
    const val MOD_MENU_DEST_ROW  = 0xFF04
    const val MOD_MENU_GUIDE_OPEN = 0xFF05
    const val MOD_MENU_GUIDE_TAB  = 0xFF06
    const val MOD_MENU_GUIDE_ITEM = 0xFF07
    const val MOD_MENU_SEARCH_TAG = 0xFF08
    const val MOD_MENU_NAMED_DEL  = 0xFF09
    const val MOD_MENU_SEARCH_BOX = 0xFF0A
    const val MOD_MENU_PATCH_SHARE  = 0xFF0B
    const val MOD_MENU_PATCH_IMPORT = 0xFF0C
    const val MOD_MENU_WAV_SHARE    = 0xFF0D
    const val MOD_MENU_WAV_EXPORT   = 0xFF0E
    const val MOD_MENU_PATCH_TAB    = 0xFF0F
    const val MOD_MENU_GUIDE_WIDE   = 0xFF10
    const val MOD_MENU_PATCH_COPY   = 0xFF11
    const val MOD_MENU_PATCH_PASTE  = 0xFF12
    const val MOD_MENU_PATCH_COPY_JSON = 0xFF13
    const val MOD_PREVIEW_SCRATCH = 0xFD00

    fun pack(kind: Int, modId: Int, subIdx: Int): Int =
        ((kind and 0x7) shl 28) or ((modId and 0xFFFF) shl 12) or (subIdx and 0xFFF)

    fun kind(id: Int): Int = (id ushr 28) and 0x7
    fun modId(id: Int): Int = (id ushr 12) and 0xFFFF
    fun subIdx(id: Int): Int = id and 0xFFF
    fun isJack(id: Int): Boolean {
        val k = kind(id)
        return k == KIND_JACK_IN || k == KIND_JACK_OUT
    }
}

/** Drawn faceplate bounds used strictly for tap-to-focus & drag-to-reorder (never enters HitMap spatial cursor!). */
data class ModuleRect(
    val modId: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val rowIdx: Int = 0,
    val slotIdx: Int = 0,
)

/**
 * Decoupled display viewport looking into any [RackCase] at integer [zoomOutSteps] and pixel-snapped scroll.
 */
class RackViewport(
    val displayIndex: Int,
    var caseIndex: Int = displayIndex,
    mode: ViewportMode = ViewportMode.RACK,
) {
    var mode = mode
        set(value) {
            if (value == field) return
            field = value
            // SELECT may be followed by a direction or A before there is a frame of the new deck.
            hits.clear()
            focusTargetId = -1
        }
    var scrollX: Int = 0
    var scrollY: Int = 0
    var maxScrollX: Int = 0
    var maxScrollY: Int = 0
    var viewW: Int = 480
    var viewH: Int = 270
    var macroTrackTop = 0
    var macroTrackHeight = 0
    var zoomOutSteps: Int = 0
    /** Maximum integer zoom-out steps available for this display's resolution (down to 1×). */
    var maxZoomOutSteps: Int = 4
    /** Remember the module on this skiff while the cursor travels along the fixed bar. */
    internal var lastRackTargetId: Int = -1
        private set
    internal var beforeHeader = -1
    var focusTargetId: Int = -1
        set(value) {
            field = value
            if (value < 0) {
                lastRackTargetId = -1
                beforeHeader = -1
            } else if (mode == ViewportMode.RACK && TargetId.modId(value) in 1 until 0xFE00) {
                lastRackTargetId = value
            }
        }
    var pendingJackId: Int = -1
    var activeRowIndex: Int = 0
    val hits = RackHitMap(this)
    val moduleRects = ArrayList<ModuleRect>(32)
    /** Drawn `(rowIdx, topY)` pairs for each visible/layout 3U row (used by drag-to-reorder & safe skiff-rail panning). */
    val rowTops = ArrayList<Pair<Int, Int>>(8)

    val jackX = HashMap<Int, Int>(96)
    val jackY = HashMap<Int, Int>(96)
    val jackColor = HashMap<Int, Int>(96)
}

class RackSession(
    val dsp: DspBridge,
    val storage: PatchStorage = MemoryPatchStorage,
    var doc: PatchDocument = PatchDocument.studioStarterUnpatchedPatch(),
) {
    val viewports = arrayOf(
        RackViewport(displayIndex = 0, caseIndex = 0, mode = ViewportMode.RACK),
        RackViewport(displayIndex = 1, caseIndex = 1, mode = ViewportMode.PERFORM),
    )
    var activeDisplay: Int = 0
    var dualDisplayActive: Boolean = false
    var gamepadConnected: Boolean = false
    var isTouchDevice: Boolean = false
    var touchBarMode: TouchBarMode = TouchBarMode.AUTO
    var knobLoupeMode: KnobLoupeMode = KnobLoupeMode.ON
    var hapticStrength: HapticStrength = HapticStrength.CRISP
    var splitViewMode: SplitViewMode = SplitViewMode.AUTO
    var jackClickEnabled: Boolean = true
    /** When true, module positions are locked against accidental title-bar drag-to-reorder (dragging title bar pans cleanly instead). */
    var rackLocked: Boolean = false
    /** When true (touch-bar PAN toggle), touching anywhere in the rack strictly pans without touching knobs, jacks, or buttons! */
    var touchPanMode: Boolean = false
    /** When true, superseded legacy modules (`SLOP·2`, `POL·2`, `VCA·2`, `CHRD·3`) are shown in `+MOD` / `REPLACE`. */
    var showLegacyModules: Boolean = false
    var welcomeSeen: Boolean = false
    /** Interactive 5-step "60s First Patch" spotlight (`-1` = inactive, `0..4` = active step). */
    var tutorialStep: Int = -1
    /** Active tab in `MenuKind.PATCHES` (`0 = PRESETS`, `1 = SYSTEMS`, `2 = MY SAVES`). */
    var patchMenuTab: Int = 0
        set(value) {
            field = value
            patchTool = null
        }
    internal var patchTool: PatchTool? = null
        private set
    var fullJuice: Boolean = true
    var adaptiveRedraw = storage.loadBoolPref("adaptive_redraw", true)
        private set
    private var interactingUntil = 0L

    fun userActivity(now: Long) { interactingUntil = now + 800 }

    fun fullRefresh(now: Long): Boolean {
        if (!adaptiveRedraw || now < interactingUntil || heldAdjust || transitioning ||
            midiLabel != "OFF" || library) return true
        if (menuKind != MenuKind.NONE) return false
        return viewports.any { vp ->
            (dualDisplayActive || vp.displayIndex == 0) && vp.mode == ViewportMode.RACK &&
                vp.moduleRects.any { doc.moduleById(it.modId)?.kind == ModuleKind.SCOP_CRT }
        }
    }
    var cableVisibility: CableVisibility = CableVisibility.FULL
    var heldAdjust: Boolean = false

    // Floating thumb-offset Cartridge pill (jack snap / module drag) & Magnified Knob Loupe telemetry
    var touchPillText: String = ""
    var touchPillX: Int = 0
    var touchPillY: Int = 0
    var touchPillDisplay: Int = -1
    var dialFineActive: Boolean = false
    var dialSideFineRatio: Float = 0f
    var dialNotchLabel: String = ""

    // Cartridge modal menu state (drawn on activeDisplay)
    var menuKind: MenuKind = MenuKind.NONE
        set(value) {
            if (value == field) return
            // A whole sequence of button events may arrive before the next animation frame.
            // Never let the take grid, a pending tap or the previous list drive a new modal.
            if (library) closeLibrary()
            patchTool = null
            menuTouchActive = false
            menuScrollOffset = -1
            menuWheelAccum = 0
            field = value
        }
    var helpOverlayHeld: Boolean = false
    var menuCategory: Int = 0
    var menuCursor: Int = 0
    /** Explicit menu list scroll offset (`-1` = follow `menuCursor`; `>= 0` = user-scrolled top row index). */
    var menuScrollOffset: Int = -1
    var menuLastComputedStart: Int = 0
    var menuLastVisibleRows: Int = 8
    var menuLastRowHeight: Int = 15
    var menuTargetModId: Int = -1
    var replaceTargetModId: Int = -1
    var addTargetCaseIndex: Int = 0
    var addTargetRowIndex: Int = 0

    // Annotated Module Guide (Blueprint) modal state
    var guideKind: ModuleKind = ModuleKind.VCO_COMPLEX
    var guideTab: Int = 0 // 0=OVERVIEW, 1=CONTROLS, 2=JACKS
    var guideWide: Boolean = false
    var guideReturnMenu: MenuKind = MenuKind.NONE
    var guideReturnCursor: Int = 0
    var guideItemCount: Int = 0

    // +MOD / REPLACE search filter & Named Patch draft
    var menuSearchQuery: String = ""
    var patchNameDraft: String = ""
    var cableSpotlightEnabled: Boolean = true

    // Multi-value picker state (Hold A or long-press on multi-choice buttons like QNT·2 Scale/Root!)
    var pickerTitle: String = ""
    var pickerModId: Int = -1
    var pickerParamIdx: Int = -1
    var pickerValueOffset: Int = 0
    var pickerOptions: List<String> = emptyList()

    // L2 shortcut chord indicator, module arrival border flash & cursor jump-back breadcrumb
    var l2ModifierHeld: Boolean = false
    var focusedModId: Int = -1
    var focusedModFlashMs: Long = 0L
    private var prevFocusDisplay: Int = -1
    private var prevFocusCase: Int = -1
    private var prevFocusTargetId: Int = -1
    private var tapBodyModId: Int = -1
    private var tapBodyDisplay: Int = -1

    // Stage 3 Improv Macro Switchboard learn state, Master Mute, Detents/Haptics & Mic callback
    var macroLearnIdx: Int = -1
    var masterMuted: Boolean = false
        private set
    var hapticsEnabled: Boolean = true
    var detentsEnabled: Boolean = true
    var rackAlign: RackAlign = RackAlign.CENTER
    var onMicRequested: ((wantLive: Boolean) -> Unit)? = null
    var onHapticTick: ((strong: Boolean) -> Unit)? = null
    var onRequestTextInput: ((title: String, initial: String, hint: String, onResult: (String) -> Unit) -> Unit)? = null
    var onSharePatch: ((name: String, json: String) -> Unit)? = null
    var onImportPatchRequested: (() -> Unit)? = null
    var onCopyToClipboard: ((label: String, text: String) -> Boolean)? = null
    var onReadFromClipboard: (() -> String?)? = null
    var onShareWavTake: ((fileName: String) -> Unit)? = null
    var onExportWavTake: ((fileName: String) -> Unit)? = null
    var onSplitViewChanged: (() -> Unit)? = null
    private var lastNotchKey: Long = -1L
    private var lastNotchValue: Float = -999f

    val diagnostics = AudioDiagnostics()
    private val undoStack = ArrayDeque<String>(24)
    private val redoStack = ArrayDeque<String>(24)

    var statusMessage: String = "PATCH READY"
        private set
    var statusMedium: String = "PATCH READY"
        private set
    var statusFull: String = "PATCH READY"
        private set
    var statusTimeMs: Long = 0L
        private set

    val telemetry = TelemetryFrame()
    private val paramFlashMs = HashMap<Int, Long>(64)

    // Active touch drag state
    var dragDisplay: Int = -1
    var dragDialTarget: Int = -1
    var dragStartX: Float = 0f
    var dragStartY: Float = 0f
    var dragStartVal: Float = 0f
    private var macroTrackDrag = 0
    private var dragLogicalY = 0
    var lastTapDialTarget: Int = -1
    var lastTapDialMs: Long = 0L
    var dragCableFromTarget: Int = -1
    var dragCableStartX: Int = 0
    var dragCableStartY: Int = 0
    private var dragCableStartScrollX: Int = 0
    private var dragCableStartScrollY: Int = 0
    private var lastAutoPanMs: Long = 0L
    /** Active edge auto-pan direction while dragging a cable (`-1`, `0`, `+1`) for visual chevrons. */
    var edgeAutoPanDirX: Int = 0
    var edgeAutoPanDirY: Int = 0
    var dragPointerX: Int = 0
    var dragPointerY: Int = 0
    var dragPanActive: Boolean = false
    var dragPanStartX: Int = 0
    var dragPanStartY: Int = 0
    var dragPanStartScrollX: Int = 0
    var dragPanStartScrollY: Int = 0
    var heldKeyModId: Int = -1
    var dragPadModId: Int = -1
    var dragPadX0: Int = 0
    var dragPadY0: Int = 0
    var dragPadW: Int = 1
    var dragPadH: Int = 1
    var dragStepModId: Int = -1
    var dragStepRowGroup: Int = 0 // 0=normal/RowA, 1=RowB (for DUAL·8)
    var dragStepCenterY: Int = 0
    var dragStepHalfH: Int = 24

    // Title-bar Drag-to-Reorder module state (PC & Touch, intra-row & cross-row!)
    var dragModPendingId: Int = -1
    private var dragModPendingWasFolded: Boolean = false
    var dragModId: Int = -1
    var dragModStartX: Int = 0
    var dragModStartY: Int = 0
    var dragModDropRow: Int = -1
    var dragModDropSlot: Int = -1
    var dragModDropGuideX: Int = 0
    var dragModDropGuideY: Int = 0

    // Tap-vs-Swipe touch scrolling & category swipe inside modal menus
    private var menuTouchActive: Boolean = false
    private var menuTouchPendingHit: Int = -1
    private var menuTouchOutsideDismiss: Boolean = false
    private var menuTouchStartX: Int = 0
    private var menuTouchStartY: Int = 0
    private var menuTouchStartScroll: Int = 0
    private var menuTouchDragged: Boolean = false
    private var menuTouchSwipedCat: Boolean = false
    private var menuWheelAccum: Int = 0

    // Left-stick rotary knob tracking (unsnapped accumulator so detents click cleanly without trapping!)
    private var stickRotaryActive = false
    private var lastStickAngle = 0.0
    private var adjustRawVal = 0f

    init {
        storage.loadTheme()?.let { Cart.theme = CartTheme.byNameOrDefault(it) }
        val legacyHaptics = storage.loadBoolPref("haptics", true)
        val savedStrength = storage.loadStringPref("haptic_strength", if (legacyHaptics) "CRISP" else "OFF")
        hapticStrength = HapticStrength.entries.firstOrNull {
            it.name.equals(savedStrength, ignoreCase = true)
        } ?: if (legacyHaptics) HapticStrength.CRISP else HapticStrength.OFF
        hapticsEnabled = hapticStrength != HapticStrength.OFF
        detentsEnabled = storage.loadBoolPref("detents", true)
        rackAlign = RackAlign.entries.firstOrNull {
            it.name.equals(storage.loadStringPref("rack_align", "CENTER"), ignoreCase = true)
        } ?: RackAlign.CENTER
        touchBarMode = TouchBarMode.entries.firstOrNull {
            it.name.equals(storage.loadStringPref("touch_bar", "AUTO"), ignoreCase = true)
        } ?: TouchBarMode.AUTO
        knobLoupeMode = KnobLoupeMode.entries.firstOrNull {
            it.name.equals(storage.loadStringPref("knob_loupe", "ON"), ignoreCase = true)
        } ?: KnobLoupeMode.ON
        splitViewMode = SplitViewMode.entries.firstOrNull {
            it.name.equals(storage.loadStringPref("split_view", "AUTO"), ignoreCase = true)
        } ?: SplitViewMode.AUTO
        jackClickEnabled = storage.loadBoolPref("jack_click", true)
        rackLocked = storage.loadBoolPref("rack_locked", false)
        showLegacyModules = storage.loadBoolPref("show_legacy_modules", false)
        welcomeSeen = storage.loadBoolPref("welcome_seen", false)
        dsp.syncFullPatch(doc)
    }

    /** True when the thumb-friendly bottom touch action bar should be rendered. */
    fun showTouchBar(): Boolean = when (touchBarMode) {
        TouchBarMode.ON -> true
        TouchBarMode.OFF -> false
        TouchBarMode.AUTO -> isTouchDevice && !gamepadConnected
    }

    /** True when the smart-docked 2× Magnified Knob Loupe HUD should render while adjusting a dial. */
    fun showKnobLoupe(): Boolean = when (knobLoupeMode) {
        KnobLoupeMode.ON -> true
        KnobLoupeMode.OFF -> false
        KnobLoupeMode.TOUCH -> isTouchDevice
    }

    fun cycleTouchBarMode(nowMs: Long) {
        val entries = TouchBarMode.entries
        touchBarMode = entries[(touchBarMode.ordinal + 1) % entries.size]
        storage.saveStringPref("touch_bar", touchBarMode.name)
        setStatus("TOUCH BAR: ${touchBarMode.label}", nowMs)
    }

    fun cycleKnobLoupeMode(nowMs: Long) {
        val entries = KnobLoupeMode.entries
        knobLoupeMode = entries[(knobLoupeMode.ordinal + 1) % entries.size]
        storage.saveStringPref("knob_loupe", knobLoupeMode.name)
        setStatus("KNOB LOUPE: ${knobLoupeMode.label}", nowMs)
    }

    fun cycleHapticStrength(nowMs: Long) {
        val entries = HapticStrength.entries
        hapticStrength = entries[(hapticStrength.ordinal + 1) % entries.size]
        hapticsEnabled = hapticStrength != HapticStrength.OFF
        storage.saveBoolPref("haptics", hapticsEnabled)
        storage.saveStringPref("haptic_strength", hapticStrength.name)
        if (hapticsEnabled) onHapticTick?.invoke(true)
        setStatus("HAPTICS: ${hapticStrength.label}", nowMs)
    }

    fun toggleHaptics(nowMs: Long) {
        hapticStrength = if (hapticsEnabled) HapticStrength.OFF else HapticStrength.CRISP
        hapticsEnabled = hapticStrength != HapticStrength.OFF
        storage.saveBoolPref("haptics", hapticsEnabled)
        storage.saveStringPref("haptic_strength", hapticStrength.name)
        if (hapticsEnabled) onHapticTick?.invoke(true)
        setStatus("HAPTICS: ${hapticStrength.label}", nowMs)
    }

    fun toggleDetents(nowMs: Long) {
        detentsEnabled = !detentsEnabled
        storage.saveBoolPref("detents", detentsEnabled)
        setStatus("NOTCHES: ${if (detentsEnabled) "ON" else "OFF"}", nowMs)
    }

    fun toggleShowLegacyModules(nowMs: Long) {
        showLegacyModules = !showLegacyModules
        storage.saveBoolPref("show_legacy_modules", showLegacyModules)
        setStatus("LEGACY MODS IN +MOD: ${if (showLegacyModules) "SHOW" else "HIDDEN"}", nowMs)
    }

    fun cycleSplitViewMode(nowMs: Long) {
        val entries = SplitViewMode.entries
        splitViewMode = entries[(splitViewMode.ordinal + 1) % entries.size]
        storage.saveStringPref("split_view", splitViewMode.name)
        onSplitViewChanged?.invoke()
        setStatus("SPLIT VIEW: ${splitViewMode.label}", nowMs)
    }

    fun toggleJackClick(nowMs: Long) {
        jackClickEnabled = !jackClickEnabled
        storage.saveBoolPref("jack_click", jackClickEnabled)
        if (jackClickEnabled) dsp.triggerJackClick(true)
        setStatus("JACK CLICK: ${if (jackClickEnabled) "ON" else "OFF"}", nowMs)
    }

    fun toggleRackLock(nowMs: Long) {
        rackLocked = !rackLocked
        storage.saveBoolPref("rack_locked", rackLocked)
        onHapticTick?.invoke(true)
        if (tutorialStep == 4) {
            tutorialStep = -1
            setStatus(
                "★ FIRST PATCH COMPLETE!",
                nowMs,
                "★ FIRST PATCH COMPLETE · TAP LCK ANYTIME TO MOVE MODS",
            )
            return
        }
        setStatus(
            if (rackLocked) "RACK LOCKED (NO DRAG)" else "RACK UNLOCKED (DRAG TITLE)",
            nowMs,
            if (rackLocked) "MOD POSITIONS LOCKED · Tap LCK to unlock" else "MOD POSITIONS UNLOCKED · Drag title bars to reorder",
        )
    }

    fun toggleTouchPanMode(nowMs: Long) {
        touchPanMode = !touchPanMode
        cancelActiveTouchDrags(preserveCableAsPending = true)
        onHapticTick?.invoke(true)
        setStatus(
            if (touchPanMode) "PAN MODE · SWIPE SAFELY" else "EDIT MODE · CONTROLS LIVE",
            nowMs,
            if (touchPanMode) "PAN MODE ON · Controls locked · Tap PAN to edit" else "EDIT MODE · Knobs, jacks & buttons live",
        )
    }

    /** Shows the first-run Welcome Card once if no autosave exists and the user has not dismissed it yet. */
    fun maybeShowWelcome(nowMs: Long): Boolean {
        if (welcomeSeen || storage.loadAutosave() != null) return false
        menuKind = MenuKind.WELCOME
        menuCursor = 0
        menuScrollOffset = -1
        setStatus("WELCOME TO PATCHCART", nowMs)
        return true
    }

    fun dismissWelcome(nowMs: Long) {
        welcomeSeen = true
        storage.saveBoolPref("welcome_seen", true)
        if (menuKind == MenuKind.WELCOME) menuKind = MenuKind.NONE
        setStatus("STUDIO STARTER READY", nowMs)
    }

    /** Launches the gentle 5-step interactive "60s First Patch" spotlight on STUDIO STARTER. */
    fun startFirstPatchTutorial(nowMs: Long) {
        welcomeSeen = true
        storage.saveBoolPref("welcome_seen", true)
        loadPrebuiltSystem(0, nowMs) // STUDIO STARTER (UNPATCHED)
        tutorialStep = 0
        menuKind = MenuKind.NONE
        setStatus("60s FIRST PATCH · STEP 1/5", nowMs, "STEP 1/5: PLUG VCO·1 [SAW] → VCF·1 [IN]")
    }

    fun skipTutorial(nowMs: Long) {
        if (tutorialStep >= 0) {
            tutorialStep = -1
            setStatus("FIRST PATCH GUIDE DISMISSED", nowMs)
        }
    }

    fun tutorialBannerText(): String? = when (tutorialStep) {
        0 -> "1/5: PLUG VCO·1 [SAW] → VCF·1 [IN]"
        1 -> "2/5: PLUG VCF·1 [LP] → OUT·M [L]"
        2 -> "3/5: TURN VCF·1 [CUTOFF] KNOB"
        3 -> "4/5: PLUG LFO·1 [SIN] → VCF·1 [FM]"
        4 -> "5/5: TAP [LCK] IN TOP BAR TO LOCK MODS"
        else -> null
    }

    /** Returns `(sourceTargetId, destTargetId)` for pulsing gold beacon rings during the 5-step guide. */
    fun tutorialBeaconTargets(): Pair<Int, Int> {
        if (tutorialStep !in 0..4) return -1 to -1
        val vco = doc.modules.firstOrNull { it.kind == ModuleKind.VCO_COMPLEX }?.id ?: -1
        val vcf = doc.modules.firstOrNull { it.kind == ModuleKind.VCF_SVF }?.id ?: -1
        val outM = doc.modules.firstOrNull { it.kind == ModuleKind.OUT_MASTER }?.id ?: -1
        val lfo = doc.modules.firstOrNull { it.kind == ModuleKind.LFO_NOISE }?.id ?: -1
        return when (tutorialStep) {
            0 -> (if (vco > 0) TargetId.pack(TargetId.KIND_JACK_OUT, vco, 0) else -1) to
                (if (vcf > 0) TargetId.pack(TargetId.KIND_JACK_IN, vcf, 0) else -1)
            1 -> (if (vcf > 0) TargetId.pack(TargetId.KIND_JACK_OUT, vcf, 0) else -1) to
                (if (outM > 0) TargetId.pack(TargetId.KIND_JACK_IN, outM, 0) else -1)
            2 -> (if (vcf > 0) TargetId.pack(TargetId.KIND_DIAL, vcf, 0) else -1) to -1
            3 -> (if (lfo > 0) TargetId.pack(TargetId.KIND_JACK_OUT, lfo, 0) else -1) to
                (if (vcf > 0) TargetId.pack(TargetId.KIND_JACK_IN, vcf, 2) else -1)
            4 -> TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_LOCK) to -1
            else -> -1 to -1
        }
    }

    private fun checkTutorialProgressOnCable(fromModId: Int, toModId: Int, nowMs: Long) {
        if (tutorialStep < 0) return
        val fromKind = doc.moduleById(fromModId)?.kind
        val toKind = doc.moduleById(toModId)?.kind
        when (tutorialStep) {
            0 -> if (fromKind == ModuleKind.VCO_COMPLEX && toKind == ModuleKind.VCF_SVF) {
                tutorialStep = 1
                onHapticTick?.invoke(true)
                setStatus("NICE! STEP 2/5: VCF·1 [LP] → OUT·M [L]", nowMs)
            }
            1 -> if (fromKind == ModuleKind.VCF_SVF && toKind == ModuleKind.OUT_MASTER) {
                tutorialStep = 2
                onHapticTick?.invoke(true)
                setStatus("SOUND LIVE! STEP 3/5: TURN VCF·1 CUTOFF", nowMs)
            }
            3 -> if (fromKind == ModuleKind.LFO_NOISE && toKind == ModuleKind.VCF_SVF) {
                tutorialStep = 4
                onHapticTick?.invoke(true)
                setStatus("ALIVE! STEP 5/5: TAP [LCK] TO LOCK MODS", nowMs)
            }
        }
    }

    private fun checkTutorialProgressOnParam(modId: Int, paramIdx: Int, nowMs: Long) {
        if (tutorialStep != 2) return
        val m = doc.moduleById(modId) ?: return
        if (m.kind == ModuleKind.VCF_SVF && paramIdx == 0) {
            tutorialStep = 3
            onHapticTick?.invoke(true)
            setStatus("GREAT SWEEP! STEP 4/5: LFO·1 → VCF·1 [FM]", nowMs)
        }
    }

    /**
     * Updates a continuous dial parameter with optional magnetic pitch/center detents and single-shot haptic tick.
     * Returns the matched [TuningHelper.Notch] if currently snapped into one.
     */
    fun updateDialWithDetent(modId: Int, paramIdx: Int, rawValue: Float, fine: Boolean, nowMs: Long): TuningHelper.Notch? {
        val m = doc.moduleById(modId)
        var finalVal = rawValue.coerceIn(0f, 1f)
        if (paramIdx >= CvExpanderRegistry.CV_ATTEN_BASE) {
            val realP = paramIdx - CvExpanderRegistry.CV_ATTEN_BASE
            var matched: TuningHelper.Notch? = null
            if (detentsEnabled) {
                val tol = if (fine) 0.010f else 0.022f
                if (kotlin.math.abs(finalVal - 0.5f) <= tol) {
                    finalVal = 0.5f
                    matched = TuningHelper.Notch(0.5f, "0% CENTER", false)
                }
            }
            val key = (modId.toLong() shl 16) or paramIdx.toLong()
            if (matched != null) {
                if (lastNotchKey != key) {
                    lastNotchKey = key
                    lastNotchValue = 0.5f
                    onHapticTick?.invoke(false)
                }
            } else if (lastNotchKey == key) {
                lastNotchKey = -1L
                lastNotchValue = -999f
            }
            updateCvAtten(modId, realP, finalVal, nowMs)
            return matched
        }
        var matched: TuningHelper.Notch? = null
        if (m != null && detentsEnabled) {
            val tol = if (fine) 0.008f else 0.018f
            val (snapped, notch) = TuningHelper.applyDetent(m.kind, paramIdx, finalVal, tol)
            finalVal = snapped
            matched = notch
        }
        val key = (modId.toLong() shl 16) or paramIdx.toLong()
        if (matched != null) {
            if (lastNotchKey != key || kotlin.math.abs(lastNotchValue - matched.value) > 0.001f) {
                lastNotchKey = key
                lastNotchValue = matched.value
                onHapticTick?.invoke(matched.strong)
            }
        } else if (lastNotchKey == key) {
            lastNotchKey = -1L
            lastNotchValue = -999f
        }
        updateParam(modId, paramIdx, finalVal, nowMs)
        if (matched != null && m != null) {
            setStatus("${m.label} ${matched.label}", nowMs, "${m.label} · ${matched.label} [NOTCH]", "${m.label} · Snapped to ${matched.label}")
        }
        return matched
    }

    fun setStatus(msg: String, nowMs: Long, medium: String = msg, full: String = medium) {
        statusMessage = msg.uppercase()
        statusMedium = medium
        statusFull = full
        statusTimeMs = nowMs
    }

    fun toggleMasterMute(nowMs: Long) {
        masterMuted = !masterMuted
        dsp.setMasterMute(masterMuted)
        setStatus(
            if (masterMuted) "AUDIO MUTED" else "AUDIO LIVE",
            nowMs,
            if (masterMuted) "MASTER MUTE ON · All sound silenced" else "MASTER MUTE OFF · Output restored",
        )
    }

    fun cycleTheme(nowMs: Long) {
        Cart.theme = Cart.theme.next()
        storage.saveTheme(Cart.theme.name)
        setStatus("THEME: ${Cart.theme.displayName}", nowMs)
    }

    fun cycleRackAlign(nowMs: Long) {
        val entries = RackAlign.entries
        rackAlign = entries[(rackAlign.ordinal + 1) % entries.size]
        storage.saveStringPref("rack_align", rackAlign.name)
        setStatus("RACK ALIGN: ${rackAlign.label}", nowMs)
    }

    fun cycleSearchTag(delta: Int, nowMs: Long) {
        val tags = SEARCH_TAGS
        val curIdx = tags.indexOfFirst {
            (it.isEmpty() && menuSearchQuery.isBlank()) ||
                (it.isNotEmpty() && menuSearchQuery.equals(it, ignoreCase = true))
        }.let { if (it < 0) 0 else it }
        val next = (curIdx + delta + tags.size) % tags.size
        applySearchTag(tags[next], nowMs)
    }

    fun panRackHorizontal(deltaPx: Int, nowMs: Long) {
        if (menuKind == MenuKind.ADD_MODULE) {
            cycleSearchTag(if (deltaPx > 0) +1 else -1, nowMs)
            return
        }
        if (menuKind == MenuKind.PATCHES) {
            val step = if (deltaPx > 0) +1 else -1
            patchMenuTab = (patchMenuTab + step + 3) % 3
            menuCursor = 0
            menuScrollOffset = -1
            return
        }
        val vp = activeViewport()
        if (vp.mode != ViewportMode.RACK) return
        val before = vp.scrollX
        vp.scrollX = (vp.scrollX + deltaPx).coerceIn(0, vp.maxScrollX)
        if (vp.scrollX != before) setStatus("PAN RACK (${vp.scrollX}px)", nowMs)
    }

    fun markFlash(modId: Int, paramIdx: Int, nowMs: Long) {
        paramFlashMs[(modId shl 8) or paramIdx] = nowMs
    }

    fun flashAmount(modId: Int, paramIdx: Int, nowMs: Long): Float {
        val t = paramFlashMs[(modId shl 8) or paramIdx] ?: return 0f
        return (1f - (nowMs - t) / 280f).coerceIn(0f, 1f)
    }

    fun activeViewport(): RackViewport = viewports[activeDisplay.coerceIn(0, 1)]

    fun refreshTelemetry() {
        dsp.readTelemetry(telemetry)
    }

    fun cycleCables(nowMs: Long) {
        if (menuKind == MenuKind.PATCHES) {
            patchTool = if (patchTool == null) PatchTool.entries.firstOrNull { it.available(this) } else null
            return
        }
        if (menuKind == MenuKind.MODULE_GUIDE) {
            toggleGuideWide(nowMs)
            return
        }
        cableVisibility = when (cableVisibility) {
            CableVisibility.FULL -> CableVisibility.DIM
            CableVisibility.DIM -> CableVisibility.HIDE
            CableVisibility.HIDE -> CableVisibility.FULL
        }
        setStatus("CABLES: ${cableVisibility.name}", nowMs)
    }

    fun cycleZoom(displayIndex: Int, nowMs: Long) {
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        val maxSteps = vp.maxZoomOutSteps.coerceAtLeast(2)
        vp.zoomOutSteps = (vp.zoomOutSteps + 1) % (maxSteps + 1)
        vp.scrollX = 0
        vp.scrollY = 0
        val scale = (maxSteps + 1 - vp.zoomOutSteps).coerceAtLeast(1)
        setStatus("ZOOM ${scale}× (STEP -${vp.zoomOutSteps})", nowMs)
    }

    fun switchDisplayOrCase(nowMs: Long) {
        if (menuKind != MenuKind.NONE) {
            if (menuKind == MenuKind.ADD_MODULE) {
                val mods = modulesInMenuCategory()
                val k = mods.getOrNull(menuCursor)
                if (k != null) {
                    openModuleGuide(k, returnTo = MenuKind.ADD_MODULE, nowMs = nowMs)
                } else {
                    setStatus("HIGHLIGHT A MODULE FOR GUIDE", nowMs)
                }
            } else if (menuKind == MenuKind.MODULE_GUIDE && guideReturnMenu != MenuKind.NONE) {
                closeModuleGuideToReturn(nowMs)
            } else if (menuKind == MenuKind.PATCHES) {
                patchMenuTab = (patchMenuTab + 1) % 3
                menuCursor = 0
                menuScrollOffset = -1
            }
            return
        }
        onButtonAUp(nowMs)
        if (dualDisplayActive) {
            activeDisplay = 1 - activeDisplay
            val vp = activeViewport()
            vp.focusTargetId = vp.hits.restoreFocus(vp.focusTargetId)
            setStatus("FOCUS: DISPLAY ${activeDisplay + 1}", nowMs)
        } else {
            val vp = viewports[0]
            vp.caseIndex = (vp.caseIndex + 1) % doc.cases.size.coerceAtLeast(1)
            vp.scrollX = 0; vp.scrollY = 0
            vp.focusTargetId = -1; vp.pendingJackId = -1
            setStatus("VIEW: ${doc.cases.getOrNull(vp.caseIndex)?.name ?: "CASE"}", nowMs)
        }
    }

    fun toggleOverviewOnSecondary(nowMs: Long) {
        if (menuKind != MenuKind.NONE) return
        if (!dualDisplayActive) {
            togglePerformMode(0, nowMs)
            return
        }
        val vp = viewports[1]
        if (activeDisplay == 1) onButtonAUp(nowMs)
        vp.mode = when (vp.mode) {
            ViewportMode.RACK -> ViewportMode.PERFORM
            ViewportMode.PERFORM -> ViewportMode.DESK
            ViewportMode.DESK -> ViewportMode.OVERVIEW
            ViewportMode.OVERVIEW -> ViewportMode.RACK
        }
        val lbl = if (vp.mode == ViewportMode.PERFORM) "MACR" else vp.mode.name
        setStatus("BOTTOM: $lbl", nowMs)
    }

    fun togglePerformMode(displayIndex: Int, nowMs: Long) {
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        vp.mode = if (vp.mode == ViewportMode.PERFORM) ViewportMode.RACK else ViewportMode.PERFORM
        if (vp.mode == ViewportMode.PERFORM) macroLearnIdx = -1
        setStatus(if (vp.mode == ViewportMode.PERFORM) "MACRO SWITCHBOARD" else "RACK VIEW", nowMs)
    }

    fun toggleDeskMode(displayIndex: Int, nowMs: Long) {
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        vp.mode = if (vp.mode == ViewportMode.DESK) ViewportMode.RACK else ViewportMode.DESK
        vp.scrollX = 0
        vp.scrollY = 0
        if (vp.mode == ViewportMode.DESK) macroLearnIdx = -1
        setStatus(
            if (vp.mode == ViewportMode.DESK) "MIXING DESK (${doc.desk.visibleChannels}CH)" else "RACK VIEW",
            nowMs,
            if (vp.mode == ViewportMode.DESK) "MIXING DESK · Patch DSK·4 to route signals · +4 expands to 16CH" else "RACK VIEW",
        )
    }

    /** Returns source module ID patched into a `DSK·4` bank feeding Desk channel [ch] (0..15), or -1 if unpatched. */
    fun deskChannelSourceModId(ch: Int): Int {
        if (ch !in 0..15) return -1
        val targetBank = ch / 4
        val targetPort = ch % 4
        for (m in doc.modules) {
            if (m.kind == ModuleKind.PLAY_DSK4 && doc.param(m.id, 0).roundToInt() == targetBank) {
                val cb = doc.cables.lastOrNull { it.toModule == m.id && it.toPort == targetPort }
                if (cb != null) return cb.fromModule
            }
        }
        return -1
    }

    /** Auto-labels Mixing Desk channel [ch] from the module patched into `DSK·4`, falling back to `CH 1..16`. */
    fun deskChannelLabel(ch: Int): String {
        val srcId = deskChannelSourceModId(ch)
        if (srcId > 0) {
            doc.moduleById(srcId)?.let { return it.label }
        }
        return "CH ${ch + 1}"
    }

    fun getDeskDialValue(sub: Int): Float {
        doc.desk.ensureSize()
        val ch = sub / 16
        val pIdx = sub % 16
        return if (ch == 16) doc.desk.masterParamValue(pIdx)
        else doc.desk.channels.getOrNull(ch)?.paramValue(pIdx) ?: 0.5f
    }

    fun formatDeskDial(sub: Int, v: Float): String {
        val ch = sub / 16
        val pIdx = sub % 16
        val pct = (v * 100f).roundToInt()
        if (ch == 16) {
            return when (pIdx) {
                0 -> "MASTER ${formatDeskGainDb(v)}"
                1 -> "BUS GLUE $pct%"
                2 -> "AUX RET A $pct%"
                3 -> "AUX RET B $pct%"
                else -> "MASTER $pct%"
            }
        }
        val lbl = deskChannelLabel(ch)
        return when (pIdx) {
            0 -> "$lbl ${formatDeskGainDb(v)}"
            1 -> "$lbl PAN ${formatDeskPan(v)}"
            4 -> "$lbl LO ${formatDeskEqDb(v)}"
            5 -> "$lbl MID ${formatDeskEqDb(v)}"
            6 -> "$lbl HI ${formatDeskEqDb(v)}"
            7 -> "$lbl COMP $pct%"
            8 -> "$lbl AUX A $pct%"
            9 -> "$lbl AUX B $pct%"
            else -> "$lbl $pct%"
        }
    }

    private fun formatDeskGainDb(v: Float): String {
        if (v <= 0.01f) return "-INF dB"
        val db = ((v - 0.75f) * 32f).roundToInt()
        return "${if (db >= 0) "+" else ""}${db}dB"
    }

    private fun formatDeskEqDb(v: Float): String {
        val db = ((v - 0.5f) * 24f).roundToInt()
        return "${if (db >= 0) "+" else ""}${db}dB"
    }

    private fun formatDeskPan(v: Float): String {
        val p = ((v - 0.5f) * 100f).roundToInt()
        return when {
            p in -3..3 -> "CTR"
            p < 0 -> "L${-p}"
            else -> "R$p"
        }
    }

    fun setDeskDialValue(sub: Int, value: Float, nowMs: Long) {
        doc.desk.ensureSize()
        val c = value.coerceIn(0f, 1f)
        val ch = sub / 16
        val pIdx = sub % 16
        if (ch == 16) {
            doc.desk.setMasterParamValue(pIdx, c)
            dsp.setDeskMasterParam(pIdx, c)
        } else if (ch in 0..15) {
            val strip = doc.desk.channels[ch]
            strip.setParamValue(pIdx, c)
            dsp.setDeskChannelParam(ch, pIdx, c)
            // If Stereo-Linked on even channel, mirror fader/EQ/comp/sends to odd partner channel!
            val pairCh = if (ch % 2 == 0) ch + 1 else ch - 1
            val evenCh = ch and 1.inv()
            if (doc.desk.channels[evenCh].stereoLink && pIdx in intArrayOf(0, 4, 5, 6, 7, 8, 9)) {
                doc.desk.channels[pairCh].setParamValue(pIdx, c)
                dsp.setDeskChannelParam(pairCh, pIdx, c)
            }
        }
        setStatus(formatDeskDial(sub, c), nowMs)
    }

    fun resetDeskDial(sub: Int, nowMs: Long) {
        val ch = sub / 16
        val pIdx = sub % 16
        val def = if (ch == 16) DeskState.defaultMasterParamValue(pIdx) else DeskChannel.defaultParamValue(pIdx)
        setDeskDialValue(sub, def, nowMs)
    }

    /** Collects up to 8 live switchboard pads from SM·4 Switched Mults + MIX·4 Mutes + transport/live toggles. */
    fun collectPerfPads(): List<PerfPadBinding> {
        val pads = mutableListOf<PerfPadBinding>()
        for (m in doc.modules) {
            if (m.kind == ModuleKind.SW_MULT) {
                val mom = doc.param(m.id, 4) >= 0.5f
                for (ch in 0..3) {
                    if (pads.size >= 8) break
                    pads += PerfPadBinding(m.id, ch, m.label, "CH${ch + 1}", ch, mom)
                }
            }
        }
        for (m in doc.modules) {
            if (m.kind == ModuleKind.MIX_4) {
                for (ch in 0..3) {
                    if (pads.size >= 8) break
                    pads += PerfPadBinding(m.id, 8 + ch, m.label, "MUTE${ch + 1}", ch, false)
                }
            }
        }
        for (m in doc.modules) {
            if (pads.size >= 8) break
            when (m.kind) {
                ModuleKind.SEQ_8 -> pads += PerfPadBinding(m.id, 1, m.label, "RUN", 3, false)
                ModuleKind.QAD_ENV -> pads += PerfPadBinding(m.id, 9, m.label, "LOOP", 2, false)
                ModuleKind.REC_WAV -> pads += PerfPadBinding(m.id, 0, m.label, "REC", 2, false)
                ModuleKind.MIC_ENV -> pads += PerfPadBinding(m.id, 4, m.label, "LIVE", 2, false)
                else -> {}
            }
        }
        return pads
    }

    var onMidi: (() -> Unit)? = null
    var onPanic: (() -> Unit)? = null
    var onSample: ((String?, Boolean) -> Unit)? = null
    var sampleLoaded = false
    var irLoaded = false
    var midiLabel = "OFF"
    var learnCC = -1
    private val ccMap = IntArray(6) { storage.loadStringPref("cc_$it", "-1").toIntOrNull() ?: -1 }
    var sceneBank = 0
    var library = false
    var takeIndex = 0
    var takeTitle = ""
    var starred = false
    var trimIn = 0
    var trimOut = 100
    private var pendingTakePatch: String? = null
    private var trimming: String? = null

    private fun anotherRecorder(source: Int) = (source != 0 && doc.desk.recArm) ||
        doc.modules.any { it.id != source && it.kind == ModuleKind.REC_WAV && it.params[0] >= 0.5f }

    fun disarmRecording() {
        doc.desk.recArm = false
        dsp.setDeskMasterParam(4, 0f)
        for (m in doc.modules) if (m.kind == ModuleKind.REC_WAV && m.params[0] >= 0.5f) {
            m.params[0] = 0f
            dsp.setParam(m.id, 0, 0f)
        }
    }

    val takeInfo = FloatArray(83)
    private var takeState = 0
    val takeName get() = diagnostics.wavTakes.getOrNull(takeIndex).orEmpty()
    val takeActions get() = listOf(
        "< PREV", "NEXT >", if (starred) "UNSTAR" else "STAR", "NAME",
        "PLAY", "LOOP", "STOP", "PATCH",
        "IN -", "IN +", "OUT -", "OUT +",
        "TRIM", if (onShareWavTake != null) "SHARE" else "COPY", if (onExportWavTake != null) "MUSIC" else "PATH", "BACK"
    )

    private fun takeSelect(i: Int) {
        val size = diagnostics.wavTakes.size
        takeIndex = if (size == 0) 0 else (i + size) % size
        trimIn = 0
        trimOut = 100
        takeTitle = storage.loadStringPref("title_$takeName", takeName)
        starred = storage.loadBoolPref("star_$takeName", false)
        takeInfo.fill(0f)
        takeState = 0
        trimming = null
        dsp.takeCommand(takeName, if (size == 0) 0 else 1, 0, 100)
    }

    private fun openLibrary() {
        dsp.readDiagnostics(diagnostics)
        diagnostics.wavTakes = diagnostics.wavTakes.sortedByDescending { storage.loadBoolPref("star_$it", false) }
        library = true
        menuCursor = 0
        menuScrollOffset = -1
        takeSelect(0)
    }

    fun closeLibrary() {
        dsp.takeCommand("", 0, 0, 100)
        library = false
        menuCursor = 14 // Return to the Take Library row in CONF.
        menuScrollOffset = -1
    }

    fun takeAction(i: Int, now: Long) {
        val name = takeName
        if (i == 15) return closeLibrary()
        if (trimming != null && i != 6) return setStatus("TRIMMING · STOP TO CANCEL", now)
        if (i in 16..17 && name.isNotEmpty()) { onSample?.invoke(name, i == 17); return }
        if (name.isEmpty()) return setStatus("RECORD A TAKE FIRST", now)
        when (i) {
            0, 1 -> takeSelect(takeIndex + if (i == 0) -1 else 1)
            2 -> { starred = !starred; storage.saveBoolPref("star_$name", starred) }
            3 -> {
                fun rename(value: String) {
                    val title = value.trim().take(32).ifEmpty { name }
                    storage.saveStringPref("title_$name", title)
                    if (name == takeName) takeTitle = title
                }
                val prompt = onRequestTextInput
                if (prompt != null) prompt("TAKE TITLE", takeTitle, "Title in library", ::rename)
                else onReadFromClipboard?.invoke()?.let { rename(it); setStatus("TITLE FROM CLIPBOARD", now) }
            }
            4, 5, 6, 12 -> {
                trimming = if (i == 12) name.removeSuffix(".wav") + "_$trimIn-$trimOut.wav" else null
                takeState = 0
                dsp.takeCommand(name, when(i) { 4 -> 2; 5 -> 3; 6 -> 0; else -> 4 }, trimIn, trimOut)
            }
            7 -> {
                val patch = storage.loadStringPref("source_$name", "")
                if (patch.isBlank()) return setStatus("NO PATCH ATTACHED", now)
                pushUndoSnapshot()
                closeLibrary()
                menuKind = MenuKind.NONE
                loadJson(patch, now)
            }
            8 -> trimIn = (trimIn - 1).coerceAtLeast(0)
            9 -> trimIn = (trimIn + 1).coerceAtMost(trimOut - 1)
            10 -> trimOut = (trimOut - 1).coerceAtLeast(trimIn + 1)
            11 -> trimOut = (trimOut + 1).coerceAtMost(100)
            13 -> if (onShareWavTake != null) onShareWavTake?.invoke(name)
                else onCopyToClipboard?.invoke("WAV", "${diagnostics.recordDir}/$name")
            14 -> if (onExportWavTake != null) onExportWavTake?.invoke(name)
                else setStatus("${diagnostics.recordDir}/$name", now)
        }
    }

    private fun pollTake(now: Long) {
        if (!library) return
        if (menuKind != MenuKind.INFO) return closeLibrary()
        dsp.takeInfo(takeInfo)
        val state = takeInfo[0].toInt()
        if (state == takeState) return
        takeState = state
        if (state < 0) {
            trimming = null
            setStatus("WAV UNAVAILABLE OR TRIM EXISTS", now)
        }
        if (state == 3) {
            val dst = trimming ?: return
            val patch = storage.loadStringPref("source_$takeName", "")
            if (patch.isNotEmpty()) storage.saveStringPref("source_$dst", patch)
            openLibrary()
            val selected = diagnostics.wavTakes.indexOf(dst)
            if (selected > 0) takeSelect(selected)
            setStatus("TRIM SAVED · ORIGINAL KEPT", now)
        }
    }

    var sceneDeck = false
    var activeScene = -1
        private set
    private var startAt = 0L
    private var barOrigin = 0L
    private var waitingForBar: Int? = null
    private var touchedMacros = 0
    private var fading: LiveScene? = null
    private var appliedMutes = false
    private val from = FloatArray(6)
    private var lastTakeStatus = 0
    val transitioning get() = fading != null
    val sceneQueued get() = fading != null && !appliedMutes

    fun sceneAction(action: Int, now: Long) {
        when (action) {
            0 -> sceneDeck = !sceneDeck
            in 1..4 -> {
                val slot = sceneBank*4 + action - 1
                val scene = doc.scenes[slot] ?: return setStatus("STORE S${slot+1} FIRST", now)
                activeScene = slot
                fading = scene
                appliedMutes = false
                touchedMacros = 0
                waitingForBar = if (doc.midiQuantize) telemetry.midiBar else null
                val bar = if (doc.barBpm > 0) 240000L / doc.barBpm else 0L
                startAt = if (bar == 0L) now else now + (bar - (now - barOrigin) % bar) % bar
                for (i in 0..5) from[i] = doc.macros[i].value
                val state = when {
                    waitingForBar != null -> "WAITING FOR MIDI BAR"
                    startAt > now -> "NEXT BAR"
                    else -> "LIVE"
                }
                setStatus("S${slot+1} $state", now)
                tickScene(now)
            }
            in 5..8 -> {
                pushUndoSnapshot()
                var mask = 0
                for (i in 0..15) if (doc.desk.channels[i].mute) mask = mask or (1 shl i)
                doc.scenes[sceneBank*4 + action - 5] = LiveScene(List(6) { doc.macros[it].value }, mask)
                setStatus("STORED S${sceneBank*4 + action - 4}", now)
            }
            9 -> {
                val values = listOf(0, 250, 500, 1000, 2000, 4000)
                doc.fadeMs = values[(values.indexOf(doc.fadeMs) + 1) % values.size]
            }
            10 -> {
                val values = listOf(0, -1, 80, 90, 100, 110, 120, 125, 128, 140, 160)
                val current = if (doc.midiQuantize) -1 else doc.barBpm
                val next = values[(values.indexOf(current) + 1) % values.size]
                doc.midiQuantize = next < 0
                doc.barBpm = maxOf(0, next)
                barOrigin = now
                if (waitingForBar != null || startAt > now) {
                    waitingForBar = null
                    fading = null
                    activeScene = -1
                }
                setStatus(when {
                    next < 0 -> "FOLLOW MIDI IN · 4/4"
                    next == 0 -> "IMMEDIATE RECALL"
                    else -> "LOCAL BAR · $next BPM"
                }, now)
            }
            19 -> sceneBank = 1 - sceneBank
            20 -> {
                onPanic?.invoke()
                learnCC = -1
                setStatus("MIDI PANIC · DISCONNECTED", now)
            }
            11 -> {
                barOrigin = now
                if (waitingForBar != null || startAt > now) {
                    waitingForBar = null
                    startAt = now
                    tickScene(now)
                }
                setStatus("BAR ONE", now)
            }
            in 12..18 -> doc.sceneMask = doc.sceneMask xor (1 shl (action - 12))
        }
    }

    fun midiBinding(i: Int): String = when {
        learnCC == i -> "MOVE"
        ccMap[i] < 0 -> "CC"
        else -> "CC${ccMap[i] ushr 8}"
    }

    private val ccValues = IntArray(6)
    fun advanceLive(now: Long) {
        val requested = dsp.liveEvent(true)
        if (requested in 1..8 && requested-1 in doc.scenes) {
            sceneBank = (requested-1)/4
            sceneAction((requested-1)%4+1, now)
        }
        ccValues.fill(-1)
        for (event in 0 until 128) {
            val cc = dsp.liveEvent(false)
            if (cc == 0) break
            val key = cc and 65535
            if (learnCC in 0..5) {
                ccMap[learnCC] = key
                storage.saveStringPref("cc_$learnCC", key.toString())
                learnCC = -1
            }
            for (i in ccMap.indices) if (ccMap[i] == key) ccValues[i] = (cc ushr 16) and 127
        }
        for (i in ccValues.indices) if (ccValues[i] >= 0) {
            setMacroValue(i, ccValues[i]/127f, now, viaMidi = true)
        }
        tickScene(now)
    }

    private fun tickScene(now: Long) {
        pollTake(now)
        val status = telemetry.takeStatus
        if (status == 0) lastTakeStatus = 0
        if (status != 0 && status != lastTakeStatus) {
            if (status > 0) {
                pendingTakePatch?.let {
                    val name = "patchcart_take_${status.toString().padStart(3,'0')}.wav"
                    storage.saveStringPref("source_$name", it)
                }
            } else if (status != -3) {
                disarmRecording()
            }
            if (status != -3) pendingTakePatch = null
            lastTakeStatus = status
            setStatus(when (status) {
                -1 -> "WAV WRITE FAILED"
                -2 -> "TAKE CUT SHORT · DISK SLOW"
                -3 -> "RECORDER BUSY"
                else -> "WAV TAKE $status SAVED"
            }, now)
        }
        val target = fading ?: return
        if (waitingForBar != null) {
            if (waitingForBar == telemetry.midiBar) return
            waitingForBar = null
            startAt = now
        }
        if (now < startAt) return
        if (!appliedMutes) {
            if (activeScene >= 0) setStatus("S${activeScene+1} LIVE", now)
            appliedMutes = true
            if (doc.sceneMask and 64 != 0) for (i in 0..15) {
                val muted = target.mutes and (1 shl i) != 0
                doc.desk.channels[i].mute = muted
                dsp.setDeskChannelParam(i, 2, if (muted) 1f else 0f)
            }
        }
        val f = if (doc.fadeMs <= 0) 1f else ((now - startAt).toFloat() / doc.fadeMs).coerceIn(0f, 1f)
        val enabled = doc.sceneMask and touchedMacros.inv()
        for (i in 0..5) if (enabled and (1 shl i) != 0) {
            setMacroValue(i, from[i] + f * (target.macros[i] - from[i]), now, true)
        }
        if (f >= 1f) fading = null
    }

    fun setMacroValue(macroIdx: Int, value: Float, nowMs: Long, scene: Boolean = false, viaMidi: Boolean = false) {
        if (!scene) {
            if (fading != null) touchedMacros = touchedMacros or (1 shl macroIdx)
            activeScene = -1
        }
        val mk = doc.macros.getOrNull(macroIdx) ?: return
        val v = value.coerceIn(0f, 1f)
        mk.value = v
        for (b in mk.bindings) {
            if ((scene || viaMidi) && doc.moduleById(b.modId)?.kind == ModuleKind.REC_WAV) continue
            val targetV = (b.min + (b.max - b.min) * v).coerceIn(0f, 1f)
            doc.setParam(b.modId, b.paramIdx, targetV)
            dsp.setParam(b.modId, b.paramIdx, targetV)
            if (!scene) markFlash(b.modId, b.paramIdx, nowMs)
        }
        if (!scene) setStatus("${mk.name}: ${(v * 100f).roundToInt()}% (${mk.bindings.size}×)", nowMs)
    }

    fun bindMacroToDial(macroIdx: Int, modId: Int, paramIdx: Int, nowMs: Long) {
        val mk = doc.macros.getOrNull(macroIdx) ?: return
        val m = doc.moduleById(modId) ?: return
        if (mk.bindings.none { it.modId == modId && it.paramIdx == paramIdx }) {
            mk.bindings += MacroBinding(modId, paramIdx, 0f, 1f)
        }
        // Relabel macro knob after the control it's assigned to (e.g. CUTOFF, DECAY, FOLD, RATE)!
        if (mk.bindings.size == 1 || mk.name.startsWith("MACRO ")) {
            mk.name = ParamFormat.paramControlName(m.kind, paramIdx)
        }
        macroLearnIdx = -1
        setStatus("BOUND M${macroIdx + 1} (${mk.name}) → ${m.label}", nowMs)
    }

    /** Returns the rack module ID currently focused in [vp], or -1 if focusing header/macro/none. */
    fun focusedModIdForViewport(vp: RackViewport): Int {
        val id = vp.focusTargetId
        if (id <= 0) return -1
        val mid = TargetId.modId(id)
        return if (mid in 1 until 0xFE00) mid else -1
    }

    /** Triggers a crisp module border flash whenever focus crosses from one module into another. */
    fun noteFocusChange(vp: RackViewport, nowMs: Long) {
        val mid = focusedModIdForViewport(vp)
        if (mid > 0) vp.moduleRects.firstOrNull { it.modId == mid }?.let { vp.activeRowIndex = it.rowIdx }
        if (mid > 0 && mid != focusedModId) {
            focusedModId = mid
            focusedModFlashMs = nowMs
        } else if (mid <= 0) {
            focusedModId = -1
        }
    }

    fun syncMicFromDoc() {
        val wantLive = doc.modules.any { it.kind == ModuleKind.MIC_ENV && doc.param(it.id, 4) >= 0.5f }
        val cb = onMicRequested
        if (cb != null) cb(wantLive) else dsp.setMicEnabled(wantLive)
    }

    fun openModuleGuide(kind: ModuleKind, returnTo: MenuKind, nowMs: Long, wide: Boolean = false) {
        guideKind = kind
        guideTab = 0
        guideWide = wide && kind.supportsWideMode()
        guideReturnMenu = returnTo
        guideReturnCursor = if (returnTo == MenuKind.ADD_MODULE) menuCursor else 0
        menuKind = MenuKind.MODULE_GUIDE
        menuCursor = 0
        menuScrollOffset = -1
        setStatus("GUIDE: ${kind.title}", nowMs, "${kind.title} · ${kind.fullName}")
    }

    fun toggleGuideWide(nowMs: Long) {
        if (!guideKind.supportsWideMode()) return
        guideWide = !guideWide
        menuCursor = 0
        menuScrollOffset = -1
        setStatus(
            if (guideWide) "BLUEPRINT: ${guideKind.title} WIDE (${guideKind.wideWidthPx()}PX)" else "BLUEPRINT: ${guideKind.title} COMPACT",
            nowMs,
        )
    }

    private fun closeModuleGuideToReturn(nowMs: Long) {
        val ret = guideReturnMenu
        menuKind = ret
        guideReturnMenu = MenuKind.NONE
        menuCursor = if (ret == MenuKind.ADD_MODULE) {
            guideReturnCursor.coerceIn(0, (menuItemCount() - 1).coerceAtLeast(0))
        } else {
            0
        }
        menuScrollOffset = -1
        setStatus("BACK TO MENU", nowMs)
    }

    fun toggleFoldModule(modId: Int, nowMs: Long): Boolean {
        val m = doc.moduleById(modId) ?: return false
        pushUndoSnapshot()
        m.folded = !m.folded
        if (m.folded) m.expanded = false
        val vp = activeViewport()
        vp.focusTargetId = primaryTargetForModule(m)
        noteFocusChange(vp, nowMs)
        setStatus(if (m.folded) "FOLDED ${m.label}" else "UNFOLDED ${m.label}", nowMs)
        return true
    }

    fun toggleExpandCvModule(modId: Int, nowMs: Long): Boolean {
        val m = doc.moduleById(modId) ?: return false
        if (!CvExpanderRegistry.supportsExpander(m.kind)) {
            setStatus("${m.label} HAS NO EXTRA CV KNOBS", nowMs)
            return false
        }
        pushUndoSnapshot()
        m.expanded = !m.expanded
        if (m.expanded) m.folded = false
        val vp = activeViewport()
        noteFocusChange(vp, nowMs)
        val n = CvExpanderRegistry.slotsFor(m.kind).size
        setStatus(
            if (m.expanded) "${m.label} CV WING OPEN ($n JACKS)" else "${m.label} CV WING COLLAPSED",
            nowMs,
            if (m.expanded) "${m.label} CV EXPANDER · $n un-CV'd dials + bipolar attenuverters" else "${m.label} CV WING COLLAPSED · Patched CV stays active!",
        )
        return true
    }

    fun updateCvAtten(modId: Int, paramIdx: Int, value: Float, nowMs: Long) {
        val c = value.coerceIn(0f, 1f)
        doc.setCvAtten(modId, paramIdx, c)
        dsp.setCvAtten(modId, paramIdx, c)
        val m = doc.moduleById(modId) ?: return
        val lbl = CvExpanderRegistry.slotLabel(m.kind, paramIdx)
        val pct = ((c - 0.5f) * 200f).roundToInt()
        val pStr = if (pct > 0) "+$pct%" else "$pct%"
        setStatus("${m.label} $lbl CV $pStr", nowMs, "${m.label} $lbl CV Depth $pStr · Double-tap resets +75%")
    }

    /** Returns live CV Expander modulation delta for `(modId, paramIdx)`, or `null` if no expander cable targets it. */
    /**
     * Returns the combined live CV modulation offset (`-1..+1`) currently modulating `(modId, paramIdx)`
     * from EITHER built-in faceplate CV jacks (`NativeCvMap`) OR bolted-on CV Expander jacks (`>= 64`),
     * or `null` when no CV cable is patched to this knob.
     */
    fun liveKnobModDelta(modId: Int, paramIdx: Int): Float? {
        var hit = false
        var delta = 0f

        // 1. Bolted-on CV Expander port (`64 + paramIdx`)
        val expPort = CvExpanderRegistry.CV_PORT_BASE + paramIdx
        var expSumV = 0f
        var expHit = false
        for (cb in doc.cables) {
            if (cb.toModule == modId && cb.toPort == expPort) {
                expHit = true
                expSumV += telemetry.outPeak(cb.fromModule, cb.fromPort)
            }
        }
        if (expHit) {
            hit = true
            val depth = (doc.cvAtten(modId, paramIdx) - 0.5f) * 2f
            delta += (expSumV * 0.1f) * depth
        }

        // 2. Built-in native faceplate CV input jacks mapped to this knob!
        val mod = doc.moduleById(modId)
        if (mod != null) {
            val links = NativeCvMap.linksFor(mod.kind)
            for (i in links.indices) {
                val lnk = links[i]
                if (lnk.paramIdx != paramIdx) continue
                var nativeHit = false
                var fallbackSumV = 0f
                for (cb in doc.cables) {
                    if (cb.toModule == modId && cb.toPort == lnk.inPort) {
                        nativeHit = true
                        fallbackSumV += telemetry.outPeak(cb.fromModule, cb.fromPort)
                    }
                }
                if (nativeHit) {
                    hit = true
                    val liveIn = telemetry.inPeak(modId, lnk.inPort)
                    val v = if (liveIn != 0f) liveIn else fallbackSumV
                    val atten = if (lnk.attenParamIdx >= 0) doc.param(modId, lnk.attenParamIdx) else 1f
                    delta += v * lnk.scale * atten
                }
            }
        }

        return if (hit) delta else null
    }

    fun liveCvExpanderModDelta(modId: Int, paramIdx: Int): Float? = liveKnobModDelta(modId, paramIdx)

    fun openMenu(kind: MenuKind, nowMs: Long) {
        helpOverlayHeld = false
        replaceTargetModId = -1
        guideReturnMenu = MenuKind.NONE
        menuSearchQuery = ""
        patchNameDraft = ""
        menuKind = if (menuKind == kind) MenuKind.NONE else kind
        menuCursor = 0
        menuScrollOffset = -1
        menuTouchActive = false
        menuWheelAccum = 0
        if (menuKind == MenuKind.ADD_MODULE) {
            val vp = activeViewport()
            val defaultCase = if (vp.mode != ViewportMode.RACK) 0 else vp.caseIndex
            addTargetCaseIndex = defaultCase.coerceIn(0, doc.cases.lastIndex.coerceAtLeast(0))
            val maxRow = (doc.cases.getOrNull(addTargetCaseIndex)?.rows?.lastIndex ?: 0).coerceAtLeast(0)
            addTargetRowIndex = (if (vp.mode != ViewportMode.RACK) 0 else vp.activeRowIndex).coerceIn(0, maxRow)
        }
        if (menuKind == MenuKind.INFO) {
            dsp.readDiagnostics(diagnostics)
        }
        if (menuKind == MenuKind.MODULE_EDIT) {
            val vp = activeViewport()
            val id = TargetId.modId(vp.lastRackTargetId)
            val inRack = vp.mode == ViewportMode.RACK && vp.lastRackTargetId > 0 &&
                doc.cases.getOrNull(vp.caseIndex)?.rows?.any { id in it.moduleIds } == true
            if (!inRack || doc.moduleById(id) == null) {
                // EDIT is also present on Desk, Macros and Overview, which have no rack selection.
                menuKind = if (doc.modules.isEmpty()) MenuKind.NONE else MenuKind.PICK_MODULE_TO_EDIT
                setStatus(if (menuKind == MenuKind.NONE) "ADD A MODULE FIRST" else "CHOOSE MODULE TO EDIT", nowMs)
                return
            }
            menuTargetModId = id
        }
        setStatus(if (menuKind == MenuKind.NONE) "CLOSED MENU" else menuKind.name.replace('_', ' '), nowMs)
    }

    /** Cycles destination Skiff inside `+MOD` (`ADD_MODULE`) menu. */
    fun cycleAddTargetCase(delta: Int, nowMs: Long) {
        val count = doc.cases.size.coerceAtLeast(1)
        addTargetCaseIndex = ((addTargetCaseIndex + delta) % count + count) % count
        addTargetRowIndex = 0
        val name = doc.cases.getOrNull(addTargetCaseIndex)?.name ?: "SKIFF ${addTargetCaseIndex + 1}"
        setStatus("DEST: $name → ROW 1", nowMs)
    }

    /** Cycles destination Row inside `+MOD` (`ADD_MODULE`) menu, including `+NEW ROW`. */
    fun cycleAddTargetRow(delta: Int, nowMs: Long) {
        val c = doc.cases.getOrNull(addTargetCaseIndex) ?: return
        val choices = c.rows.size + 1 // 0..lastIndex = existing rows, rows.size = +NEW ROW
        addTargetRowIndex = ((addTargetRowIndex + delta) % choices + choices) % choices
        val rowLbl = if (addTargetRowIndex >= c.rows.size) "+NEW ROW ${c.rows.size + 1}" else "ROW ${addTargetRowIndex + 1}"
        setStatus("DEST: S${addTargetCaseIndex + 1} → $rowLbl", nowMs)
    }

    fun setHelpHold(held: Boolean, nowMs: Long) {
        if (held) {
            if (menuKind == MenuKind.NONE) {
                menuKind = MenuKind.HELP
                helpOverlayHeld = true
                setStatus(if (gamepadConnected) "KEYBINDS & CONTROLS" else "TOUCH GESTURES", nowMs)
            }
        } else if (helpOverlayHeld && menuKind == MenuKind.HELP) {
            menuKind = MenuKind.NONE
            helpOverlayHeld = false
            setStatus("PATCH READY", nowMs)
        }
    }

    fun onThreeFingerHold(held: Boolean, nowMs: Long) {
        if (held) cancelActiveTouchDrags()
        setHelpHold(held, nowMs)
    }

    fun onTwoFingerPan(displayIndex: Int, deltaLogicalX: Int, deltaLogicalY: Int) {
        if (menuKind != MenuKind.NONE) {
            if (displayIndex != activeDisplay) return
            // Two-finger drag or desktop mouse wheel smoothly scrolls the active modal menu list!
            menuWheelAccum += deltaLogicalY
            val stepPx = menuLastRowHeight.coerceAtLeast(12)
            val rows = menuWheelAccum / stepPx
            if (rows != 0) {
                menuWheelAccum -= rows * stepPx
                scrollMenuByRows(-rows)
            }
            return
        }
        cancelActiveTouchDrags(preserveCableAsPending = true)
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        vp.scrollX = (vp.scrollX - deltaLogicalX).coerceIn(0, vp.maxScrollX)
        vp.scrollY = (vp.scrollY - deltaLogicalY).coerceIn(0, vp.maxScrollY)
    }

    /** Keep the highlight attached to a visible row when switching between touch, wheel and A. */
    private fun scrollMenuTo(start: Int) {
        patchTool = null
        val total = menuItemCount()
        val visible = menuLastVisibleRows.coerceAtLeast(1)
        menuScrollOffset = start.coerceIn(0, (total - visible).coerceAtLeast(0))
        if (total > 0) {
            menuCursor = menuCursor.coerceIn(menuScrollOffset, minOf(total, menuScrollOffset + visible) - 1)
        }
    }

    fun scrollMenuByRows(deltaRows: Int) {
        val base = if (menuScrollOffset >= 0) menuScrollOffset else menuLastComputedStart
        scrollMenuTo(base + deltaRows)
    }

    fun onPinchZoom(displayIndex: Int, zoomOutDelta: Int, nowMs: Long) {
        if (menuKind != MenuKind.NONE || zoomOutDelta == 0) return
        cancelActiveTouchDrags(preserveCableAsPending = true)
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        val maxSteps = vp.maxZoomOutSteps.coerceAtLeast(2)
        val next = (vp.zoomOutSteps + zoomOutDelta).coerceIn(0, maxSteps)
        if (next != vp.zoomOutSteps) {
            vp.zoomOutSteps = next
            val scale = (maxSteps + 1 - next).coerceAtLeast(1)
            setStatus("ZOOM ${scale}× (STEP -$next)", nowMs)
        }
    }

    fun onTouchLongPress(displayIndex: Int, lx: Int, ly: Int, nowMs: Long, allowModuleEdit: Boolean = true): Boolean {
        if (menuKind != MenuKind.NONE || touchPanMode) return false
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        val bottomChromeH = Cart.FOOTER + if (showTouchBar()) RackPainter.TOUCH_BAR_H else 0
        if (ly < Cart.HEADER || ly >= vp.viewH - bottomChromeH) return false
        val hit = vp.hits.at(lx, ly)
        if (hit > 0) {
            val kind = TargetId.kind(hit)
            val modId = TargetId.modId(hit)
            val sub = TargetId.subIdx(hit)
            if (kind == TargetId.KIND_JACK_IN || kind == TargetId.KIND_JACK_OUT) {
                cancelActiveTouchDrags()
                vp.pendingJackId = -1
                unplugJack(modId, sub, kind == TargetId.KIND_JACK_OUT, nowMs)
                return true
            }
            if (kind == TargetId.KIND_BTN && openValuePickerForButton(modId, sub, nowMs)) {
                cancelActiveTouchDrags()
                return true
            }
            if (allowModuleEdit && kind == TargetId.KIND_HEADER && (sub == TargetId.HDR_MOD_TITLE || sub == TargetId.HDR_MOD_UNFOLD) && modId > 0) {
                cancelActiveTouchDrags()
                menuTargetModId = modId
                menuKind = MenuKind.MODULE_EDIT
                menuCursor = 0
                menuScrollOffset = -1
                setStatus("EDIT ${doc.moduleById(modId)?.label ?: "MOD"}", nowMs)
                return true
            }
        }
        if (!allowModuleEdit) return false
        // Right-click on any module's faceplate body also opens MODULE_EDIT (with blurb & Blueprint Guide!)
        val bodyRect = vp.moduleRects.lastOrNull { lx in it.x until (it.x + it.w) && ly in it.y until (it.y + it.h) }
        if (bodyRect != null && doc.moduleById(bodyRect.modId) != null) {
            cancelActiveTouchDrags()
            menuTargetModId = bodyRect.modId
            menuKind = MenuKind.MODULE_EDIT
            menuCursor = 0
            menuScrollOffset = -1
            setStatus("EDIT ${doc.moduleById(bodyRect.modId)?.label ?: "MOD"}", nowMs)
            return true
        }
        return false
    }

    /**
     * Two-finger stationary hold on touchscreen opens `MODULE_EDIT` for the module under the 2-finger midpoint
     * (never conflicting with 1-finger title-bar drag-to-reorder or 2-finger pan/pinch!).
     */
    fun onTwoFingerHold(displayIndex: Int, midLx: Int, midLy: Int, nowMs: Long): Boolean {
        if (menuKind != MenuKind.NONE || touchPanMode) return false
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        if (vp.mode != ViewportMode.RACK) return false
        val bottomChromeH = Cart.FOOTER + if (showTouchBar()) RackPainter.TOUCH_BAR_H else 0
        if (midLy < Cart.HEADER || midLy >= vp.viewH - bottomChromeH) return false
        val bodyRect = vp.moduleRects.lastOrNull { midLx in it.x until (it.x + it.w) && midLy in it.y until (it.y + it.h) }
        val modId = bodyRect?.modId ?: focusedModIdForViewport(vp)
        val m = doc.moduleById(modId) ?: return false
        cancelActiveTouchDrags()
        activeDisplay = displayIndex.coerceIn(0, 1)
        menuTargetModId = m.id
        menuKind = MenuKind.MODULE_EDIT
        menuCursor = 0
        menuScrollOffset = -1
        onHapticTick?.invoke(true)
        setStatus("EDIT ${m.label}", nowMs)
        return true
    }

    data class ValuePickerSpec(
        val title: String,
        val paramIdx: Int,
        val options: List<String>,
        val valueOffset: Int = 0,
    )

    /** Returns value picker spec for any multi-choice (>2 option) module button, or null if simple toggle. */
    fun buttonChoicesFor(kind: ModuleKind, sub: Int): ValuePickerSpec? {
        val noteList = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val scaleList = ParamFormat.SCALE_FULL_NAMES
        return when (kind) {
            ModuleKind.BUS_6       -> ValuePickerSpec("BUS·6 CHANNEL BANK", 0, listOf("BANK A (B1-B6)", "BANK B (B7-B12)", "BANK C (B13-B18)", "BANK D (B19-B24)"))
            ModuleKind.VCO_COMPLEX -> if (sub in 0..2) ValuePickerSpec("VCO·1 WAVEFORM", 2, listOf("SAW", "TRIANGLE", "PULSE")) else null
            ModuleKind.VCO_TZFM    -> if (sub in 0..2) ValuePickerSpec("VCO·2 WAVEFORM", 2, listOf("SINE", "SAW", "PULSE")) else null
            ModuleKind.VCF_SVF     -> if (sub in 0..2) ValuePickerSpec("VCF·1 FILTER MODE", 3, listOf("LOW-PASS", "BAND-PASS", "HIGH-PASS")) else null
            ModuleKind.LFO_NOISE   -> ValuePickerSpec("LFO·1 SHAPE", 2, listOf("SINE", "TRIANGLE", "SAW", "SQUARE", "SAMPLE & HOLD"))
            ModuleKind.A151_SWITCH -> ValuePickerSpec("SW·4 SWITCH STEPS", 0, listOf("2 STEPS", "3 STEPS", "4 STEPS"))
            ModuleKind.A156_QUANT  -> if (sub == 0) ValuePickerSpec("QNT·2 MUSICAL SCALE", 0, scaleList) else ValuePickerSpec("QNT·2 ROOT KEY", 1, noteList)
            ModuleKind.LFSR_REG    -> ValuePickerSpec("LFSR·1 TAP MATRIX", 3, listOf("MAXIMAL", "FIBONACCI", "ASYMMETRIC", "RING LOOP"))
            ModuleKind.LPG_DUAL    -> ValuePickerSpec("LPG·2 CH${sub + 1} MODE", if (sub == 0) 2 else 5, listOf("LOW-PASS", "BOTH (LPG)", "VCA ONLY"))
            ModuleKind.VCF_JUNE    -> if (sub == 0) {
                ValuePickerSpec("JUN·6 STATIC HPF", 3, listOf("HPF OFF", "LOW (80 Hz)", "MID (220 Hz)", "HIGH (520 Hz)"))
            } else {
                ValuePickerSpec("JUN·6 BBD CHORUS", 4, listOf("CHORUS OFF", "CHORUS I", "CHORUS II"))
            }
            ModuleKind.PLL_SYNC    -> if (sub == 1) ValuePickerSpec("PLL·1 VCO WAVE", 4, listOf("SQUARE", "SAW", "TRIANGLE")) else null
            ModuleKind.PHS_VC      -> ValuePickerSpec("PHS·1 ALL-PASS STAGES", 3, listOf("4 STAGES", "6 STAGES", "8 STAGES"))
            ModuleKind.ALIS_OSC    -> ValuePickerSpec("ALIS·1 DIGITAL MODE", 4, listOf("ALIASING", "3-NOTE CHORD", "WAVETABLE", "DIGITAL NOISE"))
            ModuleKind.WOBL_LFO    -> ValuePickerSpec("WOBL·1 PHYSICS MODEL", 3, listOf("BASIC LFO", "TWANG SPRING", "DOUBLE PENDULUM", "STEPPED CHAOS", "PHASED TWIN"))
            ModuleKind.VOX_PLUK    -> ValuePickerSpec("PLUK·1 EXCITER", 5, listOf("PICK", "MALLET", "BOW", "NOISE"))
            ModuleKind.VOX_BELL    -> ValuePickerSpec("BELL·2 FM RATIO", 1, listOf("0.5× SUB", "1:1 UNISON", "3:2 FIFTH", "2:1 OCTAVE", "2.76 BELL", "3:1 HARMONIC", "4:1 BRIGHT", "5.4 CLANG"))
            ModuleKind.VOX_DRON    -> ValuePickerSpec("DRON·3 CHORD VOICING", 1, listOf("OCTAVES", "POWER 5TH", "MINOR TRIAD", "MAJOR TRIAD", "MINOR 7TH", "MAJOR 9TH", "SUSPENDED 4", "CLUSTER"))
            ModuleKind.VOX_CHIP    -> if (sub == 0) {
                ValuePickerSpec("CHIP·4 WAVEFORM", 1, listOf("12.5% PULSE", "25% PULSE", "50% SQUARE", "4-BIT TRIANGLE"))
            } else {
                ValuePickerSpec("CHIP·4 FAST ARP", 2, listOf("ARP OFF", "MINOR ARP", "MAJOR ARP", "OCTAVE ARP", "FIFTH ARP", "DIMINISHED"))
            }
            ModuleKind.DRM_ZAP     -> ValuePickerSpec("ZAP·1 SWEEP CURVE", 5, listOf("EXPONENTIAL", "LINEAR", "DISCO BOUNCE"))
            // Wave 6 multi-value pickers
            ModuleKind.SEQ_DUAL8   -> when (sub) {
                1 -> ValuePickerSpec("LANE·8 LAST STEP A", 2, (1..8).map { "LAST A: STEP $it" }, valueOffset = 1)
                2 -> ValuePickerSpec("LANE·8 DIRECTION A", 3, listOf("FORWARD", "REVERSE", "PENDULUM", "RANDOM", "CV ADDRESS"))
                3 -> ValuePickerSpec("LANE·8 FIRST STEP A", 29, (1..8).map { "FIRST A: STEP $it" }, valueOffset = 1)
                4 -> ValuePickerSpec("LANE·8 ROW A RANGE", 30, listOf("1V (1 OCTAVE)", "2V (2 OCTAVES)", "4V (4 OCTAVES)", "QNT 2V (CHROMATIC)"))
                in 10..17 -> ValuePickerSpec("LANE·8 STEP ${sub - 9} SWITCH", 21 + (sub - 10), listOf("— OFF / SKIP", "▲ TRIG 1", "▼ TRIG 2"))
                24 -> ValuePickerSpec("LANE·8 FIRST STEP B", 37, (1..8).map { "FIRST B: STEP $it" }, valueOffset = 1)
                25 -> ValuePickerSpec("LANE·8 LAST STEP B", 38, (1..8).map { "LAST B: STEP $it" }, valueOffset = 1)
                26 -> ValuePickerSpec("LANE·8 DIRECTION B", 39, listOf("FORWARD", "REVERSE", "PENDULUM", "RANDOM", "CV ADDRESS"))
                27 -> ValuePickerSpec("LANE·8 ROW B RANGE", 40, listOf("1V (1 OCTAVE)", "2V (2 OCTAVES)", "5V (MOD CV)", "QNT 2V (CHROMATIC)"))
                else -> null
            }
            ModuleKind.SEQ_GRID8   -> when {
                sub == 1 -> ValuePickerSpec("GRID·8 STEP VIEW", 19, listOf("STEPS 1-8 (COMPACT)", "STEPS 9-16 (COMPACT)", "ALL 16 STEPS (WIDE)"))
                sub in 30..37 -> ValuePickerSpec("GRID·8 CH${sub - 29} LENGTH", 9 + (sub - 30), (1..16).map { "$it STEPS" }, valueOffset = 1)
                else -> null
            }
            ModuleKind.SEQ_CART4   -> when (sub) {
                0 -> ValuePickerSpec("CART·4 MODE", 16, listOf("WRAP", "SNAKE", "PING-PONG", "RANDOM"))
                1 -> ValuePickerSpec("CART·4 SCALE", 17, scaleList)
                in 10..25 -> ValuePickerSpec("CART·4 CELL ${sub - 9} NOTE", sub - 10, (0..24).map { "${noteList[it % 12]}${4 + it / 12}" })
                else -> null
            }
            ModuleKind.SEQ_TURG1   -> when (sub) {
                0 -> ValuePickerSpec("TURG·1 LOOP LENGTH", 1, listOf("2 STEPS", "4 STEPS", "5 STEPS", "7 STEPS", "8 STEPS", "12 STEPS", "16 STEPS"))
                1 -> ValuePickerSpec("TURG·1 SCALE", 3, scaleList)
                else -> null
            }
            ModuleKind.CLK_POLY6   -> when (sub) {
                1 -> ValuePickerSpec("POLY·6 MOD ACTION", 3, listOf("NONE", "ROTATE RATIOS", "HALF-TIME TOGGLE", "PING-MUTE", "HUMANIZE"))
                in 10..15 -> ValuePickerSpec("POLY·6 CH${sub - 9} RATIO", 4 + (sub - 10), ParamFormat.POLY6_RATIOS.toList())
                else -> null
            }
            ModuleKind.CV_PROG4    -> when (sub) {
                0 -> ValuePickerSpec("PROG·4 CLOCKS / BAR", 0, listOf("4 CLOCKS", "8 CLOCKS", "16 CLOCKS", "32 CLOCKS"))
                in 10..13 -> ValuePickerSpec("PROG·4 BAR ${sub - 9} ROOT", 2 + (sub - 10), noteList)
                in 20..23 -> ValuePickerSpec("PROG·4 BAR ${sub - 19} CHORD", 6 + (sub - 20), listOf("MAJOR", "MINOR", "DOMINANT 7", "MAJOR 7", "SUS 4", "DIMINISHED"))
                else -> null
            }
            ModuleKind.CV_CHRD3    -> when (sub) {
                0 -> ValuePickerSpec("CHRD·3 SCALE", 0, scaleList)
                1 -> ValuePickerSpec("CHRD·3 KEY", 1, noteList)
                2 -> ValuePickerSpec("CHRD·3 VOICING", 2, listOf("CLOSE TRIAD", "OPEN VOICING", "DROP-2 JAZZ", "SUSPENDED", "POWER OCTAVE"))
                else -> null
            }
            ModuleKind.SEQ_MARK1   -> when (sub) {
                0 -> ValuePickerSpec("MARK·1 SCALE", 3, scaleList)
                1 -> ValuePickerSpec("MARK·1 KEY", 4, noteList)
                else -> null
            }
            ModuleKind.CLK_SWNG4   -> if (sub == 1) ValuePickerSpec("SWNG·4 ACCENT DIV", 4, listOf("EVERY 2", "EVERY 3", "EVERY 4", "EVERY 6", "EVERY 8")) else null
            ModuleKind.MOD_QUADL   -> when (sub) {
                0 -> ValuePickerSpec("QUAD·L SYNC MODE", 3, listOf("FREE SPREAD", "QUADRATURE 90°", "PHASE FAN", "CLOCK DIVIDE"))
                1 -> ValuePickerSpec("QUAD·L WAVEFORM", 4, listOf("SINE", "TRIANGLE", "RAMP SAW", "SQUARE"))
                else -> null
            }
            ModuleKind.MOD_CURV8   -> if (sub == 2) ValuePickerSpec("CURV·8 STAGES", 4, (1..8).map { "$it STAGES" }, valueOffset = 1) else null
            // Wave 7 multi-value pickers
            ModuleKind.OSC_FDIV2   -> ValuePickerSpec("FDIV·2 OUTPUT MODE", 5, listOf("AUDIO ±5V SQUARE", "CLOCK 0..+10V", "UNDERTONE SAW"))
            ModuleKind.CV_ALU8     -> ValuePickerSpec("ALU·8 OPERATION", 0, listOf("RUNGLER SHIFT", "BITWISE XOR", "BITWISE AND", "ANALOG + BIT ADD", "ANALOG + BIT DIFF", "BIT-SHIFT ROTATE"))
            ModuleKind.FX_RAIN8    -> when (sub) {
                0 -> ValuePickerSpec("RAIN·8 TAP RHYTHM", 5, listOf("EVEN GRID", "EUCLIDEAN", "BOUNCING BALL", "ACCELERATE", "DECELERATE", "PING-PONG"))
                1 -> ValuePickerSpec("RAIN·8 ACTIVE TAPS", 6, (2..8).map { "$it TAPS" })
                2 -> ValuePickerSpec("RAIN·8 ENGINE MODE", 7, listOf("MULTI-TAP ECHO", "TUNED COMB RES", "FREEZE CLOUD"))
                else -> null
            }
            ModuleKind.VOX_RESO3   -> ValuePickerSpec("RESO·3 MODEL", 5, listOf("MODAL BAR / BELL", "SYMPATHETIC STRINGS", "BOWED / PLUCK STRING"))
            ModuleKind.MOD_CHAO1   -> ValuePickerSpec("CHAO·1 ATTRACTOR", 3, listOf("LORENZ BUTTERFLY", "ROSSLER SPIRAL", "HALVORSEN 3-FOLD"))
            ModuleKind.FX_TAPE3    -> ValuePickerSpec("TAPE·3 STEREO MODE", 5, listOf("DIMENSION CHORUS", "3-PHASE ENSEMBLE", "VHS LO-FI TAPE"))
            // Phase 2 + Wave 8 multi-value pickers
            ModuleKind.PLAY_DSK4   -> ValuePickerSpec("DSK·4 DESK BANK", 0, listOf("CHANNELS 1–4", "CHANNELS 5–8", "CHANNELS 9–12", "CHANNELS 13–16", "AUX A & B RETURNS"))
            ModuleKind.ENV_MSEG1   -> ValuePickerSpec("MSEG·1 MODE", 6, listOf("1-SHOT DAHDSR", "LOOPING LFO", "BOUNCING BALL"))
            ModuleKind.OSC_WAVE1   -> ValuePickerSpec("WAVE·1 TABLE BANK", 4, listOf("ANALOG MORPH", "ORGAN DRAWBAR", "GLASS FM", "VOCAL FORMANT", "BRASS PHASE-DIST", "BELL INHARMONIC", "METAL RING", "CHIP 4-BIT"))
            ModuleKind.FX_DRIV1    -> ValuePickerSpec("DRIV·1 CIRCUIT", 4, listOf("WARM TAPE", "TRIODE TUBE", "OCTAVE FUZZ", "WAVE-FOLD"))
            ModuleKind.FX_FLNG1    -> ValuePickerSpec("FLNG·1 SWEEP MODE", 5, listOf("THRU-ZERO FLANGER", "JET FLANGER", "BARBERPOLE UP", "BARBERPOLE DOWN"))
            // Wave 9 (100-Module Milestone!) multi-value pickers
            ModuleKind.DRM_BRK8    -> if (sub == 0) ValuePickerSpec("BRK·8 BREAK KIT", 5, listOf("BROTHER (SOUL BREAK)", "THINK (FUNK HAT)", "APACHE (BONGO FUNK)", "HOTPANT (SHUFFLE)", "ELECTRO (80S BOX)", "LIVE IN (1-BAR CAP)")) else null
            ModuleKind.MOD_OCTA8   -> if (sub == 0) ValuePickerSpec("OCTA·8 MOD BANK", 5, listOf("POLYLFO (/8..×3)", "GATES (POLYRHYTHM)", "STEP CV (S&H)", "ENVELOPE (RAMPS)", "SHIFT 8 (CANON)", "HYBRID (ALL-IN-1)")) else null
            ModuleKind.OSC_PD1     -> if (sub == 0) ValuePickerSpec("PD·1 WAVEFORM", 5, listOf("PD SAW", "PD SQUARE", "PD PULSE", "DOUBLE SINE", "RESONANT SAW", "RESONANT TRI", "RESONANT TRAP")) else null
            // Wave 10 (v1.1.0) multi-value pickers
            ModuleKind.SEQ_STAG8   -> when (sub) {
                0 -> ValuePickerSpec("STAG·8 SCALE", 24, ParamFormat.SCALE_FULL_NAMES)
                1 -> ValuePickerSpec("STAG·8 PLAYHEAD DIR", 26, listOf("FORWARD", "REVERSE", "PING-PONG", "RANDOM"))
                else -> null
            }
            ModuleKind.SEQ_DICE1   -> if (sub == 0) ValuePickerSpec("DICE·1 SCALE", 0, ParamFormat.SCALE_FULL_NAMES) else null
            ModuleKind.OSC_QVCO4   -> when (sub) {
                0 -> ValuePickerSpec("QVCO·4 STACK MODE", 1, listOf("INDEP (4× 1V/OCT)", "UNISON SWARM", "CHORD STACK", "OCTAVE STACK"))
                1 -> ValuePickerSpec("QVCO·4 WAVEFORM", 2, listOf("SAW (POLYBLEP)", "TRIANGLE", "PULSE (PWM)", "PURE SINE"))
                else -> null
            }
            ModuleKind.CV_VOIC4    -> when (sub) {
                0 -> ValuePickerSpec("VOIC·4 SCALE", 0, ParamFormat.SCALE_FULL_NAMES)
                1 -> ValuePickerSpec("VOIC·4 KEY", 1, listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"))
                2 -> ValuePickerSpec("VOIC·4 CHORD QUALITY", 2, listOf("DIATONIC 7TH", "MAJOR 7TH", "MINOR 7TH", "DOMINANT 7TH", "SUS4", "ADD9", "MINOR 9TH", "DIMINISHED 7TH"))
                3 -> ValuePickerSpec("VOIC·4 INVERSION", 3, listOf("ROOT POSITION", "1ST INVERSION", "2ND INVERSION", "3RD INVERSION"))
                4 -> ValuePickerSpec("VOIC·4 VOICING", 4, listOf("CLOSE", "DROP-2", "OPEN", "WIDE"))
                else -> null
            }
            ModuleKind.MOD_WOGL1   -> if (sub == 0) ValuePickerSpec("WOGL·1 ATTRACTOR SNAP", 3, listOf("FREE CHAOS", "SNAP 8-STEP LOOP", "SNAP 16-STEP LOOP")) else null
            ModuleKind.VOX_CENT3   -> if (sub == 0) ValuePickerSpec("CENT·3 CHORD INTERVAL", 4, listOf("MAJOR TRIAD", "MINOR TRIAD", "5TH + OCTAVE", "SUS4", "MAJOR 7TH", "MINOR 7TH", "OCTAVE STACK", "JUST 4:5:6")) else null
            ModuleKind.FX_LOOP4    -> if (sub == 2) ValuePickerSpec("LOOP·4 TAPE WINDOW", 6, listOf("1 SECOND (1 BAR)", "2 SECONDS (2 BAR)", "3 SECONDS (3 BAR)", "4 SECONDS (4 BAR)")) else null
            // Wave 11 (v1.2.0-dev) multi-value pickers
            ModuleKind.CV_MRPH4    -> when (sub) {
                0 -> ValuePickerSpec("MRPH·4 VOLTAGE RANGE", 3, listOf("0..+5V UNIPOLAR", "±5V BIPOLAR", "0..+10V FULL"))
                1 -> ValuePickerSpec("MRPH·4 EDIT CORNER", 4, listOf("NW (TOP-LEFT)", "NE (TOP-RIGHT)", "SW (BOTTOM-LEFT)", "SE (BOTTOM-RIGHT)"))
                else -> null
            }
            ModuleKind.SEQ_PROB4   -> when (sub) {
                1 -> ValuePickerSpec("PROB·4 SCENE", 2, listOf("S1 NORMAL", "S2 SPARSE (55%)", "S3 ROTATED +5TH", "S4 DENSE + RATCHET"))
                2 -> ValuePickerSpec("PROB·4 SCALE", 3, ParamFormat.SCALE_FULL_NAMES)
                3 -> ValuePickerSpec("PROB·4 LOOP LENGTH", 5, (1..8).map { "$it STEPS" }, valueOffset = 1)
                5 -> ValuePickerSpec("PROB·4 EDIT LANE", 4, listOf("LANE 1", "LANE 2", "LANE 3", "LANE 4"))
                else -> null
            }
            ModuleKind.VCF_OTA2    -> if (sub == 1) ValuePickerSpec("OTA·2 ROUTING", 4, listOf("STEREO LINKED", "DUAL SPREAD", "SERIES 36 dB")) else null
            ModuleKind.MOD_CP3     -> ValuePickerSpec("CP3·3 CLIP CIRCUIT", 6, listOf("ASYM CP3 TRANSISTOR", "WARM TUBE SOFT", "HARD CLIP"))
            ModuleKind.OSC_RING2   -> when (sub) {
                0 -> ValuePickerSpec("RING·2 VCO 1 WAVE", 1, listOf("TRIANGLE", "SAW (POLYBLEP)", "VARIABLE PULSE", "WHITE NOISE"))
                1 -> ValuePickerSpec("RING·2 VCO 2 WAVE", 4, listOf("SAW (POLYBLEP)", "SQUARE", "NARROW PULSE", "RING MOD"))
                2 -> ValuePickerSpec("RING·2 VCO 2 OCTAVE", 5, listOf("-1 OCTAVE", "0 OCTAVE", "+1 OCTAVE", "+2 OCTAVES"))
                else -> null
            }
            else -> null
        }
    }

    /** Opens the compact multi-value picker modal if `(modId, sub)` is a multi-choice button. */
    fun openValuePickerForButton(modId: Int, sub: Int, nowMs: Long): Boolean {
        val m = doc.moduleById(modId) ?: return false
        val spec = buttonChoicesFor(m.kind, sub) ?: return false
        pickerTitle = spec.title
        pickerModId = modId
        pickerParamIdx = spec.paramIdx
        pickerValueOffset = spec.valueOffset
        pickerOptions = spec.options
        menuKind = MenuKind.VALUE_PICKER
        menuCursor = (doc.param(modId, pickerParamIdx).roundToInt() - pickerValueOffset).coerceIn(0, pickerOptions.lastIndex)
        onHapticTick?.invoke(false)
        setStatus("PICK: $pickerTitle", nowMs)
        return true
    }

    /** Called after ~300ms hold on gamepad A: opens VALUE_PICKER if focused on a multi-choice button. */
    fun onButtonAHold(nowMs: Long): Boolean {
        if (menuKind != MenuKind.NONE) return false
        val id = activeViewport().focusTargetId
        if (id <= 0 || TargetId.kind(id) != TargetId.KIND_BTN) return false
        return openValuePickerForButton(TargetId.modId(id), TargetId.subIdx(id), nowMs)
    }

    /** Moves focus cursor straight to [modId]'s first primary control & scrolls camera cleanly to it. */
    fun focusModuleById(displayIndex: Int, modId: Int, nowMs: Long, recordBreadcrumb: Boolean = true): Boolean {
        val m = doc.moduleById(modId) ?: return false
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        if (recordBreadcrumb && vp.focusTargetId > 0) {
            prevFocusDisplay = activeDisplay
            prevFocusCase = activeViewport().caseIndex
            prevFocusTargetId = activeViewport().focusTargetId
        }
        activeDisplay = displayIndex.coerceIn(0, 1)
        // Ensure the skiff/row containing modId is visible on this viewport
        var foundCase = -1
        var foundRow = 0
        var modX = 4
        for ((ci, c) in doc.cases.withIndex()) {
            for ((ri, r) in c.rows.withIndex()) {
                var rx = 4
                for (id in r.moduleIds) {
                    if (id == modId) { foundCase = ci; foundRow = ri; modX = rx; break }
                    rx += (doc.moduleById(id)?.displayWidthPx() ?: 84) + RackPainter.MOD_GAP
                }
                if (foundCase >= 0) break
            }
            if (foundCase >= 0) break
        }
        if (foundCase < 0) return false
        vp.mode = ViewportMode.RACK
        if (vp.caseIndex != foundCase) {
            vp.caseIndex = foundCase
            vp.scrollX = 0; vp.scrollY = 0
        }
        vp.activeRowIndex = foundRow
        // The previous frame's limits may describe another skiff, or the rack before a new
        // row was added. drawRackCase clamps these offsets against the new layout.
        val gap = if (showTouchBar()) RackPainter.ROW_GAP_TOUCH else RackPainter.ROW_GAP
        vp.scrollX = (modX + m.displayWidthPx() / 2 - vp.viewW / 2).coerceAtLeast(0)
        vp.scrollY = foundRow * (RackPainter.ROW_HEIGHT_3U + gap)
        vp.focusTargetId = primaryTargetForModule(m)
        noteFocusChange(vp, nowMs)
        onHapticTick?.invoke(false)
        setStatus("FOCUS ${m.label}", nowMs, "${m.label} · ${m.kind.fullName}")
        return true
    }

    private fun primaryTargetForModule(m: ModuleInstance): Int = when {
        m.folded -> TargetId.pack(TargetId.KIND_HEADER, m.id, TargetId.HDR_MOD_UNFOLD)
        m.kind == ModuleKind.BUS_6 -> TargetId.pack(TargetId.KIND_JACK_IN, m.id, 0)
        m.kind == ModuleKind.SW_MULT -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.A151_SWITCH -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.A156_QUANT -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.REC_WAV -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.TUN_1 -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.SHFT_4 -> TargetId.pack(TargetId.KIND_JACK_IN, m.id, 0)
        m.kind == ModuleKind.JOY_AXIS -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind == ModuleKind.CV_MRPH4 -> TargetId.pack(TargetId.KIND_BTN, m.id, 10)
        m.kind == ModuleKind.SEQ_GRID8 -> TargetId.pack(TargetId.KIND_BTN, m.id, 100)
        m.kind == ModuleKind.SEQ_CART4 -> TargetId.pack(TargetId.KIND_BTN, m.id, 10)
        m.kind == ModuleKind.CV_PROG4 -> TargetId.pack(TargetId.KIND_BTN, m.id, 10)
        m.kind == ModuleKind.CV_CHRD3 -> TargetId.pack(TargetId.KIND_BTN, m.id, 0)
        m.kind.numParams > 0 -> TargetId.pack(TargetId.KIND_DIAL, m.id, 0)
        else -> TargetId.pack(TargetId.KIND_JACK_IN, m.id, 0)
    }

    /** Hold B + D-pad: jumps rapidly module-to-module (Left/Right along row, Up/Down across 3U rows). */
    fun jumpModuleSpatial(dx: Int, dy: Int, nowMs: Long): Boolean {
        if (menuKind != MenuKind.NONE) return false
        val vp = activeViewport()
        if (vp.mode != ViewportMode.RACK) return false
        val case = doc.cases.getOrNull(vp.caseIndex) ?: return false
        val curModId = if (vp.focusTargetId > 0) TargetId.modId(vp.focusTargetId) else -1

        var curRow = 0
        var curIdx = -1
        for ((ri, r) in case.rows.withIndex()) {
            val idx = r.moduleIds.indexOf(curModId)
            if (idx >= 0) { curRow = ri; curIdx = idx; break }
        }
        if (curIdx < 0) {
            val first = case.rows.firstOrNull()?.moduleIds?.firstOrNull() ?: return false
            return focusModuleById(activeDisplay, first, nowMs)
        }

        if (dx != 0) {
            val row = case.rows[curRow].moduleIds
            if (row.isEmpty()) return false
            val nextIdx = (curIdx + dx).coerceIn(0, row.lastIndex)
            if (nextIdx != curIdx) return focusModuleById(activeDisplay, row[nextIdx], nowMs)
            return false
        }
        if (dy != 0) {
            val nextRow = (curRow + dy).coerceIn(0, case.rows.lastIndex)
            if (nextRow == curRow && dy < 0) {
                // Jump up into Header bar from top row!
                vp.focusTargetId = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_ADD)
                setStatus("HEADER BAR · ←→ PICK ACTION", nowMs)
                return true
            }
            val targetRowIds = case.rows[nextRow].moduleIds
            if (targetRowIds.isEmpty()) return false
            val nextMod = targetRowIds[curIdx.coerceIn(0, targetRowIds.lastIndex)]
            return focusModuleById(activeDisplay, nextMod, nowMs)
        }
        return false
    }

    /** L2 + D-pad shortcut layer: Up = Master Mute, Down = Module Finder, Right = Follow Cable, Left = Jump Back! */
    fun onL2ShortcutDpad(dx: Int, dy: Int, nowMs: Long): Boolean {
        if (menuKind != MenuKind.NONE || heldAdjust) return false
        return when {
            dy < 0 -> { toggleMasterMute(nowMs); true }
            dy > 0 -> { openMenu(MenuKind.MODULE_JUMP, nowMs); true }
            dx > 0 -> followCableFromFocusedJack(nowMs)
            dx < 0 -> jumpBackToPreviousFocus(nowMs)
            else -> false
        }
    }

    /** Follows the active cable on the focused jack straight to the peer jack (even across skiffs/displays!). */
    fun followCableFromFocusedJack(nowMs: Long): Boolean {
        val vp = activeViewport()
        val id = vp.focusTargetId
        if (id <= 0 || !TargetId.isJack(id)) {
            setStatus("FOCUS A PLUGGED JACK TO FOLLOW CABLE", nowMs)
            return true
        }
        val isOut = TargetId.kind(id) == TargetId.KIND_JACK_OUT
        val modId = TargetId.modId(id)
        val port = TargetId.subIdx(id)
        val cable = doc.cables.lastOrNull {
            if (isOut) it.fromModule == modId && it.fromPort == port
            else it.toModule == modId && it.toPort == port
        }
        if (cable == null) {
            setStatus("JACK UNPLUGGED", nowMs)
            return true
        }
        val peerModId = if (isOut) cable.toModule else cable.fromModule
        val peerPort = if (isOut) cable.toPort else cable.fromPort
        val peerKind = if (isOut) TargetId.KIND_JACK_IN else TargetId.KIND_JACK_OUT

        // Pick whichever display currently shows peerModId (if dual-display), else activeDisplay
        var dstDisplay = activeDisplay
        if (dualDisplayActive) {
            for (d in 0..1) {
                val c = doc.cases.getOrNull(viewports[d].caseIndex)
                if (c != null && c.rows.any { peerModId in it.moduleIds }) {
                    dstDisplay = d; break
                }
            }
        }
        focusModuleById(dstDisplay, peerModId, nowMs, recordBreadcrumb = true)
        val peerTid = TargetId.pack(peerKind, peerModId, peerPort)
        viewports[dstDisplay].focusTargetId = peerTid
        describeTarget(peerTid, nowMs)
        return true
    }

    /** Returns cursor to previous module/jack before the last cable-follow or jump. */
    fun jumpBackToPreviousFocus(nowMs: Long): Boolean {
        if (prevFocusTargetId <= 0 || prevFocusDisplay !in 0..1) {
            setStatus("NO PREVIOUS FOCUS TO RETURN TO", nowMs)
            return true
        }
        val d = prevFocusDisplay
        val c = prevFocusCase
        val tid = prevFocusTargetId
        prevFocusTargetId = -1
        activeDisplay = d
        val vp = viewports[d]
        if (c in doc.cases.indices) vp.caseIndex = c
        val modId = TargetId.modId(tid)
        if (modId > 0) focusModuleById(d, modId, nowMs, recordBreadcrumb = false)
        vp.focusTargetId = tid
        describeTarget(tid, nowMs)
        return true
    }

    /** Flat list of `(caseIdx, rowIdx, module)` for Quick-Jump Module Finder (`L2 + Down`). */
    fun allModulesForJump(): List<Triple<Int, Int, ModuleInstance>> {
        val out = mutableListOf<Triple<Int, Int, ModuleInstance>>()
        for ((ci, c) in doc.cases.withIndex()) {
            for ((ri, r) in c.rows.withIndex()) {
                for (id in r.moduleIds) {
                    val m = doc.moduleById(id) ?: continue
                    out += Triple(ci, ri, m)
                }
            }
        }
        return out
    }

    fun cancelActiveTouchDrags(preserveCableAsPending: Boolean = false) {
        if (preserveCableAsPending && dragCableFromTarget > 0 && dragDisplay in viewports.indices) {
            viewports[dragDisplay].pendingJackId = dragCableFromTarget
        }
        dragDialTarget = -1
        dragCableFromTarget = -1
        edgeAutoPanDirX = 0
        edgeAutoPanDirY = 0
        dragPanActive = false
        dragPadModId = -1
        dragStepModId = -1
        dragModPendingId = -1
        dragModId = -1
        dragModDropRow = -1
        dragModDropSlot = -1
        menuTouchActive = false
        menuTouchPendingHit = -1
        heldAdjust = false
        touchPillText = ""
        touchPillDisplay = -1
        dialFineActive = false
        dialSideFineRatio = 0f
        dialNotchLabel = ""
    }

    /**
     * Smoothly auto-pans the rack viewport whenever the user drags a patch cable close to a screen edge.
     * Called each animation frame from [RackPainter.draw] so holding near the edge glides smoothly!
     */
    fun tickEdgeAutoPan(displayIndex: Int, nowMs: Long) {
        if (dragCableFromTarget <= 0 || dragDisplay != displayIndex || menuKind != MenuKind.NONE) {
            if (dragDisplay == displayIndex || dragCableFromTarget <= 0) {
                edgeAutoPanDirX = 0
                edgeAutoPanDirY = 0
            }
            return
        }
        val vp = viewports[displayIndex.coerceIn(0, 1)]
        if (vp.mode != ViewportMode.RACK) {
            edgeAutoPanDirX = 0
            edgeAutoPanDirY = 0
            return
        }
        val dtMs = if (lastAutoPanMs > 0L) (nowMs - lastAutoPanMs).coerceIn(4L, 50L) else 16L
        lastAutoPanMs = nowMs
        val scale = dtMs / 16.0f

        val marginX = 34
        val bottomH = Cart.FOOTER + if (showTouchBar()) RackPainter.TOUCH_BAR_H else 0
        val topEdge = Cart.HEADER + 24
        val botEdge = vp.viewH - bottomH - 24

        var vx = 0f
        if (vp.maxScrollX > 0) {
            if (dragPointerX < marginX && vp.scrollX > 0) {
                val t = ((marginX - dragPointerX).toFloat() / marginX).coerceIn(0.25f, 1.0f)
                vx = -6.5f * t
            } else if (dragPointerX > vp.viewW - marginX && vp.scrollX < vp.maxScrollX) {
                val t = ((dragPointerX - (vp.viewW - marginX)).toFloat() / marginX).coerceIn(0.25f, 1.0f)
                vx = 6.5f * t
            }
        }
        var vy = 0f
        if (vp.maxScrollY > 0) {
            if (dragPointerY < topEdge && vp.scrollY > 0) {
                val t = ((topEdge - dragPointerY).toFloat() / 24f).coerceIn(0.25f, 1.0f)
                vy = -5.5f * t
            } else if (dragPointerY > botEdge && vp.scrollY < vp.maxScrollY) {
                val t = ((dragPointerY - botEdge).toFloat() / 24f).coerceIn(0.25f, 1.0f)
                vy = 5.5f * t
            }
        }
        val dx = (vx * scale).roundToInt()
        val dy = (vy * scale).roundToInt()
        if (dx != 0) vp.scrollX = (vp.scrollX + dx).coerceIn(0, vp.maxScrollX)
        if (dy != 0) vp.scrollY = (vp.scrollY + dy).coerceIn(0, vp.maxScrollY)
        edgeAutoPanDirX = when {
            vx < 0f && vp.scrollX > 0 -> -1
            vx > 0f && vp.scrollX < vp.maxScrollX -> +1
            else -> 0
        }
        edgeAutoPanDirY = when {
            vy < 0f && vp.scrollY > 0 -> -1
            vy > 0f && vp.scrollY < vp.maxScrollY -> +1
            else -> 0
        }
    }

    /** Short human-readable label for a pending tap-to-patch jack (e.g. `VCF·1 [LP]`). */
    fun pendingJackLabel(vp: RackViewport): String? {
        val pid = vp.pendingJackId
        if (pid <= 0) return null
        val m = doc.moduleById(TargetId.modId(pid)) ?: return null
        val isOut = TargetId.kind(pid) == TargetId.KIND_JACK_OUT
        val jn = ParamFormat.jackName(m.kind, TargetId.subIdx(pid), isOut)
        return "${m.label} [$jn]"
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(toJson())
        if (undoStack.size > 20) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(nowMs: Long) {
        if (undoStack.isEmpty()) {
            setStatus("NOTHING TO UNDO", nowMs)
            return
        }
        redoStack.addLast(toJson())
        val prev = undoStack.removeLast()
        doc = json.decodeFromString(prev)
        resetViewportsAndSync()
        setStatus("UNDO (${undoStack.size} LEFT)", nowMs)
    }

    fun redo(nowMs: Long) {
        if (redoStack.isEmpty()) {
            setStatus("NOTHING TO REDO", nowMs)
            return
        }
        undoStack.addLast(toJson())
        val next = redoStack.removeLast()
        doc = json.decodeFromString(next)
        resetViewportsAndSync()
        setStatus("REDO (${redoStack.size} LEFT)", nowMs)
    }

    fun newBlankPatch(nowMs: Long) {
        pushUndoSnapshot()
        tutorialStep = -1
        doc = PatchDocument.blankPatch()
        // Make the new rack visible while preserving an independent secondary deck.
        viewports[0].mode = ViewportMode.RACK
        activeViewport().mode = ViewportMode.RACK
        resetViewportsAndSync()
        menuKind = MenuKind.NONE
        activeViewport().focusTargetId = TargetId.pack(TargetId.KIND_HEADER, 0, TargetId.HDR_ADD)
        setStatus("NEW BLANK SKIFF", nowMs, "NEW BLANK SKIFF · +MOD to add modules")
    }

    fun loadFeaturedPreset(index: Int, nowMs: Long) {
        val entry = PatchDocument.FEATURED_PRESETS.getOrNull(index) ?: return
        tutorialStep = -1
        pushUndoSnapshot()
        doc = entry.build()
        viewports[0].mode = ViewportMode.RACK
        viewports[1].mode = when {
            entry.name.contains("DESK") -> ViewportMode.DESK
            else -> ViewportMode.PERFORM
        }
        resetViewportsAndSync()
        menuKind = MenuKind.NONE
        setStatus("LOADED: ${entry.name}", nowMs)
    }

    fun loadPrebuiltSystem(index: Int, nowMs: Long) {
        val entry = PatchDocument.PREBUILT_SYSTEMS.getOrNull(index) ?: return
        tutorialStep = -1
        pushUndoSnapshot()
        doc = entry.build()
        viewports[0].mode = ViewportMode.RACK
        viewports[1].mode = ViewportMode.PERFORM
        resetViewportsAndSync()
        menuKind = MenuKind.NONE
        setStatus("SYSTEM: ${entry.name} (UNPATCHED)", nowMs)
    }

    fun loadFactoryPreset(index: Int, nowMs: Long) {
        val preset = PatchDocument.FACTORY_PRESETS.getOrNull(index) ?: return
        tutorialStep = -1
        pushUndoSnapshot()
        doc = preset.second()
        viewports[0].mode = ViewportMode.RACK
        viewports[1].mode = when {
            preset.first.contains("DESK") -> ViewportMode.DESK
            index == 0 -> ViewportMode.PERFORM
            else -> ViewportMode.RACK
        }
        resetViewportsAndSync()
        menuKind = MenuKind.NONE
        setStatus("LOADED: ${preset.first}", nowMs)
    }

    fun saveUserSlot(slot: Int, nowMs: Long) {
        val ok = storage.saveSlot(slot, toJson())
        menuKind = MenuKind.NONE
        setStatus(if (ok) "SAVED USER SLOT ${slot + 1}" else "SAVE FAILED", nowMs)
    }

    fun loadUserSlot(slot: Int, nowMs: Long) {
        val raw = storage.loadSlot(slot)
        if (raw == null) {
            setStatus("SLOT ${slot + 1} EMPTY", nowMs, "SLOT ${slot + 1} EMPTY · Use SAVE TO SLOT below")
            return
        }
        loadJson(raw, nowMs)
        menuKind = MenuKind.NONE
    }

    fun resetPatch(nowMs: Long) = loadFactoryPreset(0, nowMs)

    private fun resetViewportsAndSync() {
        cancelActiveTouchDrags()
        heldKeyModId = -1
        stickRotaryActive = false
        prevFocusTargetId = -1
        fading = null
        activeScene = -1
        waitingForBar = null
        sceneDeck = doc.scenes.isNotEmpty()
        sceneBank = 0
        learnCC = -1
        while (doc.macros.size < 6) doc.macros += MacroKnob("MACRO ${doc.macros.size + 1}", 0.5f)
        macroLearnIdx = -1
        for (i in viewports.indices) {
            viewports[i].caseIndex = i.coerceAtMost(doc.cases.lastIndex.coerceAtLeast(0))
            viewports[i].scrollX = 0
            viewports[i].scrollY = 0
            viewports[i].activeRowIndex = 0
            viewports[i].hits.clear()
            viewports[i].focusTargetId = -1
            viewports[i].pendingJackId = -1
        }
        dsp.syncFullPatch(doc)
        syncMicFromDoc()
    }

    // ---- Rotary Left-Stick Knob Turning (Hold A + rotate Left Stick CW/CCW!) ---

    fun onLeftStick(lx: Float, ly: Float, fine: Boolean, nowMs: Long): Boolean {
        if (!heldAdjust || menuKind != MenuKind.NONE) {
            stickRotaryActive = false
            return false
        }
        val mag = hypot(lx.toDouble(), ly.toDouble())
        if (mag < 0.35) {
            stickRotaryActive = false
            return false
        }
        // On Android, +X is right and +Y is down, so clockwise rotation increases atan2(ly, lx)!
        val angle = kotlin.math.atan2(ly.toDouble(), lx.toDouble())
        if (!stickRotaryActive) {
            stickRotaryActive = true
            lastStickAngle = angle
            return true
        }
        var dAngle = angle - lastStickAngle
        while (dAngle > PI) dAngle -= 2.0 * PI
        while (dAngle < -PI) dAngle += 2.0 * PI
        lastStickAngle = angle

        if (kotlin.math.abs(dAngle) < 0.004) return true
        val revs = (dAngle / (2.0 * PI)).toFloat()
        val vp = activeViewport()
        val id = vp.focusTargetId
        if (id <= 0) return false
        val kind = TargetId.kind(id)
        val modId = TargetId.modId(id)
        val sub = TargetId.subIdx(id)

        if (kind == TargetId.KIND_DIAL) {
            val sens = if (fine) 0.12f else 0.45f
            if (modId == TargetId.MOD_MACRO_DIAL) {
                val cur = doc.macros.getOrNull(sub)?.value ?: 0.5f
                setMacroValue(sub, (cur + revs * sens).coerceIn(0f, 1f), nowMs)
            } else if (modId == TargetId.MOD_DESK_DIAL) {
                val cur = getDeskDialValue(sub)
                setDeskDialValue(sub, (cur + revs * sens).coerceIn(0f, 1f), nowMs)
            } else {
                adjustRawVal = (adjustRawVal + revs * sens).coerceIn(0f, 1f)
                updateDialWithDetent(modId, sub, adjustRawVal, fine, nowMs)
            }
            return true
        } else if (kind == TargetId.KIND_SEQ_STEP) {
            adjustSeqStepBy(modId, sub, revs, fine, isRotary = true, nowMs = nowMs)
            return true
        }
        return false
    }

    private fun adjustSeqStepBy(modId: Int, sub: Int, amount: Float, fine: Boolean, isRotary: Boolean, nowMs: Long) {
        val m = doc.moduleById(modId) ?: return
        when (m.kind) {
            ModuleKind.SEQ_DUAL8 -> {
                val pIdx = if (sub < 8) 5 + sub else 13 + (sub - 8)
                val step = if (isRotary) amount * (if (fine) 0.14f else 0.50f) else amount * (if (fine) 0.015f else 0.05f)
                val nv = (doc.param(modId, pIdx) + step).coerceIn(0f, 1f)
                updateParam(modId, pIdx, nv, nowMs)
            }
            ModuleKind.MOD_CURV8 -> {
                val pIdx = 5 + sub.coerceIn(0, 7)
                val step = if (isRotary) amount * (if (fine) 0.14f else 0.50f) else amount * (if (fine) 0.015f else 0.05f)
                val nv = (doc.param(modId, pIdx) + step).coerceIn(0f, 1f)
                updateParam(modId, pIdx, nv, nowMs)
            }
            ModuleKind.OSC_HARM8 -> {
                val pIdx = 4 + sub.coerceIn(0, 7)
                val step = if (isRotary) amount * (if (fine) 0.14f else 0.50f) else amount * (if (fine) 0.015f else 0.05f)
                val nv = (doc.param(modId, pIdx) + step).coerceIn(0f, 1f)
                updateParam(modId, pIdx, nv, nowMs)
            }
            else -> {
                val delta = if (isRotary) amount * 18f else amount
                val nv = (doc.param(modId, 2 + sub) + delta).coerceIn(-12f, 24f)
                updateParam(modId, 2 + sub, nv, nowMs)
                setStatus("STEP ${sub + 1}: ${if (nv >= 0) "+" else ""}${nv.roundToInt()} ST", nowMs)
            }
        }
    }

    // ---- Controller Spatial Snap & Menu Navigation -------------------------

    fun onDpad(dx: Int, dy: Int, fine: Boolean, nowMs: Long) {
        if (menuKind != MenuKind.NONE) {
            val currentTool = patchTool
            if (currentTool != null) {
                val tools = PatchTool.entries.filter { it.available(this) }
                patchTool = if (dy != 0 || tools.isEmpty()) null
                    else tools[(tools.indexOf(currentTool) + dx + tools.size) % tools.size]
                return
            }
            menuScrollOffset = -1
            if (library) {
                menuCursor = when {
                    menuCursor >= 16 && dx != 0 -> if (menuCursor == 16) 17 else 16
                    menuCursor >= 16 -> if (dy < 0) menuCursor - 2 else menuCursor - 14
                    dy < 0 && menuCursor < 4 -> 16
                    dy > 0 && menuCursor >= 12 -> 16
                    dx != 0 -> (menuCursor + dx + 16) % 16
                    else -> menuCursor + 4*dy
                }
                return
            }
            if (menuKind == MenuKind.ADD_MODULE && dx != 0) {
                val n = ModuleCategory.entries.size
                menuCategory = (menuCategory + dx + n) % n
                menuSearchQuery = ""
                menuCursor = 0
                return
            }
            if (menuKind == MenuKind.MODULE_GUIDE && dx != 0) {
                guideTab = (guideTab + dx + 3) % 3
                menuCursor = 0
                return
            }
            if (menuKind == MenuKind.PATCHES && dx != 0) {
                patchMenuTab = (patchMenuTab + dx + 3) % 3
                menuCursor = 0
                return
            }
            val count = menuItemCount()
            if (count > 0 && dy != 0) {
                menuCursor = (menuCursor + dy + count) % count
            }
            return
        }

        val vp = activeViewport()
        if (heldAdjust && vp.focusTargetId > 0) {
            val kind = TargetId.kind(vp.focusTargetId)
            val modId = TargetId.modId(vp.focusTargetId)
            val sub = TargetId.subIdx(vp.focusTargetId)
            val delta = dx - dy
            if (kind == TargetId.KIND_DIAL) {
                val step = if (fine) 0.01f else 0.04f
                if (modId == TargetId.MOD_MACRO_DIAL) {
                    val cur = doc.macros.getOrNull(sub)?.value ?: 0.5f
                    setMacroValue(sub, (cur + delta * step).coerceIn(0f, 1f), nowMs)
                } else if (modId == TargetId.MOD_DESK_DIAL) {
                    val cur = getDeskDialValue(sub)
                    setDeskDialValue(sub, (cur + delta * step).coerceIn(0f, 1f), nowMs)
                } else {
                    adjustRawVal = (adjustRawVal + delta * step).coerceIn(0f, 1f)
                    updateDialWithDetent(modId, sub, adjustRawVal, fine, nowMs)
                }
            } else if (kind == TargetId.KIND_SEQ_STEP) {
                adjustSeqStepBy(modId, sub, delta.toFloat(), fine, isRotary = false, nowMs = nowMs)
            }
            return
        }
        val prev = vp.focusTargetId
        val inHeader = vp.hits.isHeader(prev)
        // Up followed by Down is reversible even where the nearest chip is far to the right.
        val next = if (inHeader && dy > 0 && vp.hits.isVisible(vp.beforeHeader))
            vp.beforeHeader else vp.hits.moveSpatial(prev, dx, dy)
        if (next > 0 && next != prev) {
            vp.beforeHeader = if (!inHeader && vp.hits.isHeader(next)) prev else -1
            vp.focusTargetId = next
            noteFocusChange(vp, nowMs)
            autoScrollToTarget(vp, next)
            describeTarget(next, nowMs)
        } else if (!inHeader && !vp.hits.isPinned(prev) &&
            (vp.mode == ViewportMode.RACK || vp.mode == ViewportMode.DESK)) {
            // If cursor is at the edge of the visible rack and more modules/rows lie off-screen, pan smoothly!
            val oldX = vp.scrollX
            val oldY = vp.scrollY
            if (dx != 0) vp.scrollX = (vp.scrollX + dx * 84).coerceIn(0, vp.maxScrollX)
            if (dy != 0) vp.scrollY = (vp.scrollY + dy * 114).coerceIn(0, vp.maxScrollY)
            if (vp.scrollX != oldX || vp.scrollY != oldY) {
                setStatus("PAN RACK (${vp.scrollX}, ${vp.scrollY})", nowMs)
            }
        }
    }

    private fun autoScrollToTarget(vp: RackViewport, tid: Int) {
        if (TargetId.kind(tid) == TargetId.KIND_HEADER && TargetId.modId(tid) == 0) return
        if (vp.mode != ViewportMode.RACK && vp.mode != ViewportMode.DESK) return
        if (vp.hits.isPinned(tid)) return
        val cx = vp.hits.focusX(tid)
        val cy = vp.hits.focusY(tid)
        val rightEdge = vp.hits.scrollRight
        val marginX = 36
        val marginY = 32
        if (cx < marginX && vp.scrollX > 0) {
            vp.scrollX = (vp.scrollX - (marginX - cx + 28)).coerceIn(0, vp.maxScrollX)
        } else if (cx > rightEdge - marginX && vp.scrollX < vp.maxScrollX) {
            vp.scrollX = (vp.scrollX + (cx - (rightEdge - marginX) + 28)).coerceIn(0, vp.maxScrollX)
        }
        if (cy < 20 + marginY && vp.scrollY > 0) {
            vp.scrollY = (vp.scrollY - (20 + marginY - cy + 28)).coerceIn(0, vp.maxScrollY)
        } else if (cy > vp.viewH - 16 - marginY && vp.scrollY < vp.maxScrollY) {
            vp.scrollY = (vp.scrollY + (cy - (vp.viewH - 16 - marginY) + 28)).coerceIn(0, vp.maxScrollY)
        }
    }

    fun onButtonADown(nowMs: Long) {
        if (menuKind != MenuKind.NONE) {
            patchTool?.let { tool ->
                if (tool.available(this)) executeMenuHit(TargetId.pack(TargetId.KIND_BTN, tool.target, 0), nowMs)
                else patchTool = null
                return
            }
            executeMenuItem(menuCursor, nowMs)
            return
        }
        val vp = activeViewport()
        val id = vp.focusTargetId
        if (id <= 0) {
            vp.focusTargetId = vp.hits.firstId()
            return
        }
        val kind = TargetId.kind(id)
        val modId = TargetId.modId(id)
        val sub = TargetId.subIdx(id)
        when (kind) {
            TargetId.KIND_DIAL -> {
                if (macroLearnIdx >= 0 && modId != TargetId.MOD_MACRO_DIAL && modId != TargetId.MOD_DESK_DIAL && sub < CvExpanderRegistry.CV_ATTEN_BASE) {
                    bindMacroToDial(macroLearnIdx, modId, sub, nowMs)
                    return
                }
                heldAdjust = true
                stickRotaryActive = false
                adjustRawVal = when {
                    modId == TargetId.MOD_MACRO_DIAL -> doc.macros.getOrNull(sub)?.value ?: 0.5f
                    modId == TargetId.MOD_DESK_DIAL -> getDeskDialValue(sub)
                    sub >= CvExpanderRegistry.CV_ATTEN_BASE -> doc.cvAtten(modId, sub - CvExpanderRegistry.CV_ATTEN_BASE)
                    else -> doc.param(modId, sub)
                }
            }
            TargetId.KIND_SEQ_STEP -> {
                heldAdjust = true
                stickRotaryActive = false
            }
            TargetId.KIND_BTN -> invokeButton(modId, sub, nowMs)
            TargetId.KIND_KEY -> {
                heldKeyModId = modId
                updateParam(modId, 0, sub.toFloat(), nowMs)
                updateParam(modId, 1, 1f, nowMs)
                setStatus("NOTE +$sub ST", nowMs)
            }
            TargetId.KIND_JACK_IN, TargetId.KIND_JACK_OUT -> handleJackAction(vp, id, nowMs)
            TargetId.KIND_HEADER -> invokeHeaderAction(vp, modId, sub, nowMs)
        }
    }

    fun onButtonAUp(nowMs: Long) {
        heldAdjust = false
        stickRotaryActive = false
        if (heldKeyModId > 0) {
            updateParam(heldKeyModId, 1, 0f, nowMs)
            heldKeyModId = -1
        }
    }

    fun onButtonB(nowMs: Long) {
        if (patchTool != null) {
            patchTool = null
            return
        }
        if (library) return closeLibrary()
        if (menuKind != MenuKind.NONE) {
            if (menuKind == MenuKind.MODULE_GUIDE && guideReturnMenu != MenuKind.NONE) {
                closeModuleGuideToReturn(nowMs)
                return
            }
            if (menuKind == MenuKind.WELCOME) {
                dismissWelcome(nowMs)
                return
            }
            menuKind = MenuKind.NONE
            replaceTargetModId = -1
            guideReturnMenu = MenuKind.NONE
            setStatus("CLOSED MENU", nowMs)
            return
        }
        val vp = activeViewport()
        if (vp.pendingJackId > 0) {
            vp.pendingJackId = -1
            setStatus("PATCH CANCELLED", nowMs)
            return
        }
        val id = vp.focusTargetId
        if (id > 0 && TargetId.isJack(id)) {
            unplugJack(TargetId.modId(id), TargetId.subIdx(id), TargetId.kind(id) == TargetId.KIND_JACK_OUT, nowMs)
        } else if (id > 0 && TargetId.kind(id) == TargetId.KIND_SEQ_STEP) {
            val modId = TargetId.modId(id)
            val step = TargetId.subIdx(id)
            val m = doc.moduleById(modId)
            when (m?.kind) {
                ModuleKind.SEQ_DUAL8 -> {
                    val sIdx = step % 8
                    val nextSw = ((doc.param(modId, 21 + sIdx).roundToInt() + 1) % 3).toFloat()
                    updateParam(modId, 21 + sIdx, nextSw, nowMs)
                }
                ModuleKind.MOD_CURV8 -> {
                    val pIdx = 5 + step.coerceIn(0, 7)
                    updateParam(modId, pIdx, 0.5f, nowMs)
                }
                ModuleKind.OSC_HARM8 -> {
                    val pIdx = 4 + step.coerceIn(0, 7)
                    val cur = doc.param(modId, pIdx)
                    updateParam(modId, pIdx, if (cur > 0.05f) 0f else 0.75f, nowMs)
                }
                else -> {
                    val nextGate = if (doc.param(modId, 10 + step) >= 0.5f) 0f else 1f
                    updateParam(modId, 10 + step, nextGate, nowMs)
                    setStatus("STEP ${step + 1} GATE ${if (nextGate > 0.5f) "ON" else "OFF"}", nowMs)
                }
            }
        }
    }

    // ---- Menu Logic --------------------------------------------------------

    /** Typed search / patch-name character input when `+MOD` or `PATCHES` modal is open (desktop keyboard). */
    fun onMenuTextChar(ch: Char, nowMs: Long): Boolean {
        val up = ch.uppercaseChar()
        if (menuKind == MenuKind.ADD_MODULE) {
            if (menuSearchQuery.length < 18) {
                menuSearchQuery += up
                menuCursor = 0
                setStatus("FILTER: $menuSearchQuery", nowMs)
            }
            return true
        }
        if (menuKind == MenuKind.PATCHES) {
            if (patchNameDraft.length < 20) {
                patchNameDraft += up
                setStatus("PATCH NAME: $patchNameDraft", nowMs)
            }
            return true
        }
        return false
    }

    fun onMenuBackspace(nowMs: Long): Boolean {
        if (menuKind == MenuKind.ADD_MODULE && menuSearchQuery.isNotEmpty()) {
            menuSearchQuery = menuSearchQuery.dropLast(1)
            menuCursor = 0
            setStatus(if (menuSearchQuery.isEmpty()) "FILTER CLEARED" else "FILTER: $menuSearchQuery", nowMs)
            return true
        }
        if (menuKind == MenuKind.PATCHES && patchNameDraft.isNotEmpty()) {
            patchNameDraft = patchNameDraft.dropLast(1)
            setStatus(if (patchNameDraft.isEmpty()) "NAME CLEARED" else "PATCH NAME: $patchNameDraft", nowMs)
            return true
        }
        return false
    }

    fun applySearchTag(tag: String, nowMs: Long) {
        menuSearchQuery = if (menuSearchQuery.equals(tag, ignoreCase = true)) "" else tag
        menuCursor = 0
        menuScrollOffset = -1
        setStatus(if (menuSearchQuery.isEmpty()) "ALL IN CATEGORY" else "FILTER: $menuSearchQuery", nowMs)
    }

    fun saveNamedPatchQuick(nowMs: Long) {
        val prompt = onRequestTextInput
        if (patchNameDraft.isBlank() && prompt != null) {
            prompt("SAVE NAMED PATCH", doc.name, "Patch name") { entered ->
                val trimmed = entered.trim().uppercase().take(24)
                if (trimmed.isNotEmpty()) {
                    patchNameDraft = trimmed
                    saveNamedPatchCommit(nowMs)
                }
            }
            return
        }
        saveNamedPatchCommit(nowMs)
    }

    private fun saveNamedPatchCommit(nowMs: Long) {
        val existing = storage.listNamedPatches()
        val chosen = patchNameDraft.trim().ifEmpty {
            val base = doc.name.trim().ifEmpty { "USER PATCH" }.take(14)
            var candidate = "$base ${existing.size + 1}"
            var n = existing.size + 2
            while (candidate in existing) {
                candidate = "$base ${n++}"
            }
            candidate
        }
        doc.name = chosen
        val ok = storage.saveNamedPatch(chosen, toJson())
        patchNameDraft = ""
        menuKind = MenuKind.NONE
        setStatus(if (ok) "SAVED PATCH: $chosen" else "SAVE FAILED", nowMs)
    }

    fun loadNamedPatch(name: String, nowMs: Long) {
        val raw = storage.loadNamedPatch(name)
        if (raw == null) {
            setStatus("COULD NOT LOAD $name", nowMs)
            return
        }
        pushUndoSnapshot()
        loadJson(raw, nowMs)
        menuKind = MenuKind.NONE
    }

    fun deleteNamedPatch(name: String, nowMs: Long) {
        if (storage.deleteNamedPatch(name)) {
            menuCursor = menuCursor.coerceAtMost((menuItemCount() - 1).coerceAtLeast(0))
            setStatus("DELETED PATCH: $name", nowMs)
        }
    }

    private fun matchesCrossCategoryTag(k: ModuleKind, tag: String): Boolean = when (tag) {
        "CLOCK" -> k in setOf(
            ModuleKind.CLK_LOGIC, ModuleKind.CLK_POLY6, ModuleKind.CLK_SWNG4, ModuleKind.EUCL_4,
            ModuleKind.SEQ_GRID8, ModuleKind.BRST_1, ModuleKind.OSC_FDIV2, ModuleKind.MOD_OCTA8,
            ModuleKind.DRM_BRK8, ModuleKind.LFO_NOISE, ModuleKind.MOD_QUADL, ModuleKind.SEQ_8, ModuleKind.SEQ_DUAL8,
            ModuleKind.SEQ_STAG8, ModuleKind.SEQ_DICE1, ModuleKind.SEQ_PROB4,
        )
        "CHORD" -> k in setOf(
            ModuleKind.VOX_DRON, ModuleKind.VOX_CHIP, ModuleKind.ALIS_OSC, ModuleKind.CV_PROG4,
            ModuleKind.CV_CHRD3, ModuleKind.SEQ_CART4, ModuleKind.OSC_HARM8, ModuleKind.VOX_RESO3,
            ModuleKind.OSC_QVCO4, ModuleKind.CV_VOIC4, ModuleKind.VOX_CENT3,
        )
        "PITCH" -> k in setOf(
            ModuleKind.A156_QUANT, ModuleKind.ADD_PREC, ModuleKind.A170_SLEW, ModuleKind.TUN_1,
            ModuleKind.CV_CHRD3, ModuleKind.CV_PROG4, ModuleKind.SHFT_4, ModuleKind.CV_SH2,
            ModuleKind.CV_TOOL6, ModuleKind.PLL_SYNC, ModuleKind.CV_VOIC4, ModuleKind.PLAY_ESP1,
        )
        "CHAOS" -> k in setOf(
            ModuleKind.CV_SH2, ModuleKind.LFSR_REG, ModuleKind.CV_ALU8, ModuleKind.NOIS_SH,
            ModuleKind.MOD_CHAO1, ModuleKind.WOBL_LFO, ModuleKind.SEQ_TURG1, ModuleKind.SEQ_MARK1,
            ModuleKind.CLK_LOGIC, ModuleKind.MOD_OCTA8, ModuleKind.BRST_1, ModuleKind.SEQ_DICE1, ModuleKind.MOD_WOGL1,
            ModuleKind.SEQ_PROB4,
        )
        "LOGIC" -> k in setOf(
            ModuleKind.COMP_RECT, ModuleKind.BOOL_4, ModuleKind.A151_SWITCH, ModuleKind.SW_MULT,
            ModuleKind.CV_ALU8, ModuleKind.CV_TOOL6, ModuleKind.CLK_LOGIC, ModuleKind.SLOP_2, ModuleKind.ENV_FUNC4,
        )
        "STEREO" -> k in setOf(
            ModuleKind.DLY_BBD, ModuleKind.REV_SPRING, ModuleKind.MIX_4, ModuleKind.VCF_JUNE,
            ModuleKind.VOX_DRON, ModuleKind.FX_RAIN8, ModuleKind.FX_CLUD1, ModuleKind.FX_GRAN1,
            ModuleKind.VOX_RESO3, ModuleKind.FX_TAPE3, ModuleKind.FX_DYN2, ModuleKind.FX_VOC8,
            ModuleKind.FX_DRIV1, ModuleKind.FX_FLNG1, ModuleKind.DRM_BRK8, ModuleKind.PLAY_DSK4,
            ModuleKind.OUT_MASTER, ModuleKind.REC_WAV, ModuleKind.FX_LOOP4, ModuleKind.VCF_OTA2,
        )
        "WEST" -> k in setOf(
            ModuleKind.CXO_DUAL, ModuleKind.OSC_PHAS2, ModuleKind.LPG_DUAL, ModuleKind.FOLD_RING,
            ModuleKind.VOX_BELL, ModuleKind.DRM_BONG, ModuleKind.ENV_FUNC4, ModuleKind.SLOP_2,
            ModuleKind.ENV_FUNC, ModuleKind.CV_SH2, ModuleKind.SEQ_TURG1, ModuleKind.WOBL_LFO,
            ModuleKind.MOD_WOGL1, ModuleKind.VOX_CENT3, ModuleKind.CV_MRPH4,
        )
        "MIX" -> k in setOf(
            ModuleKind.MIX_4, ModuleKind.PLAY_DSK4, ModuleKind.VCA_MIX, ModuleKind.MOD_VCA4,
            ModuleKind.MTX_3, ModuleKind.XFAD_2, ModuleKind.SW_MULT, ModuleKind.ADD_PREC,
            ModuleKind.CV_TOOL6, ModuleKind.POL_SCALE, ModuleKind.UTIL_ATTEN, ModuleKind.MOD_CP3,
        )
        else -> false
    }

    fun modulesInMenuCategory(): List<ModuleKind> {
        val visible = if (showLegacyModules) ModuleKind.entries else ModuleKind.entries.filter { !it.isLegacySuperseded() }
        val q = menuSearchQuery.trim().uppercase()
        if (q.isNotEmpty()) {
            if (q in SEARCH_TAGS && q.isNotEmpty()) {
                return visible.filter { matchesCrossCategoryTag(it, q) }
            }
            val tokens = q.split(' ').filter { it.isNotEmpty() }
            return visible.filter { k ->
                val g = ModuleGuides.guideFor(k)
                val hay = "${k.title} ${k.fullName} ${k.category.label} ${g.summary}".uppercase()
                tokens.all { hay.contains(it) }
            }
        }
        val cat = ModuleCategory.entries[menuCategory.coerceIn(0, ModuleCategory.entries.lastIndex)]
        return visible.filter { it.category == cat }
    }

    fun moduleEditHasExpander(): Boolean {
        val m = doc.moduleById(menuTargetModId) ?: return false
        return CvExpanderRegistry.supportsExpander(m.kind)
    }

    fun moduleEditHasWideMode(): Boolean {
        val m = doc.moduleById(menuTargetModId) ?: return false
        return m.kind.supportsWideMode()
    }

    fun toggleWideModule(modId: Int, nowMs: Long) {
        val m = doc.moduleById(modId) ?: return
        if (!m.kind.supportsWideMode()) return
        pushUndoSnapshot()
        val nextWide = !m.isWideActive()
        m.wide = nextWide
        if (nextWide && m.folded) m.folded = false
        if (m.kind == ModuleKind.SEQ_GRID8) {
            updateParam(modId, 19, if (nextWide) 2f else 0f, nowMs)
        }
        onHapticTick?.invoke(true)
        setStatus(
            if (nextWide) "${m.label} → WIDE (${m.kind.wideWidthPx()}PX)" else "${m.label} → COMPACT (${m.kind.widthPx}PX)",
            nowMs,
        )
    }

    fun moduleEditTuneActions(): List<TuningHelper.TuneAction> {
        val m = doc.moduleById(menuTargetModId) ?: return emptyList()
        return TuningHelper.editActionsFor(m.kind)
    }

    fun menuItemCount(): Int = when (menuKind) {
        MenuKind.ADD_MODULE -> if (replaceTargetModId > 0) modulesInMenuCategory().size else modulesInMenuCategory().size + 3
        MenuKind.PATCHES -> when (patchMenuTab.coerceIn(0, 2)) {
            0 -> PatchDocument.FEATURED_PRESETS.size
            1 -> PatchDocument.PREBUILT_SYSTEMS.size + 1 // + NEW BLANK RACK
            else -> 1 + storage.listNamedPatches().size + 8 // SaveNamed + Named + 4 Load + 4 Save
        }
        MenuKind.MODULE_EDIT -> 9 + (if (moduleEditHasWideMode()) 1 else 0) + (if (moduleEditHasExpander()) 1 else 0) + moduleEditTuneActions().size
        MenuKind.INFO -> if (library) 18 else 19 // Theme, Rack Align, Touch Bar, Split View, Knob Loupe, Haptics, Jack Click, Notches, Legacy Mods, Master Mute, 60s Guide, Undo, Redo, Organize Rack
        MenuKind.WELCOME -> 3 // Play Live Patch, 60s First Patch, Start Unpatched
        MenuKind.VALUE_PICKER -> pickerOptions.size
        MenuKind.MODULE_JUMP, MenuKind.PICK_MODULE_TO_EDIT -> allModulesForJump().size
        MenuKind.MODULE_GUIDE -> guideItemCount
        MenuKind.HELP, MenuKind.NONE -> 0
    }

    fun executeMenuItem(index: Int, nowMs: Long) {
        val vp = activeViewport()
        when (menuKind) {
            MenuKind.ADD_MODULE -> {
                val mods = modulesInMenuCategory()
                if (replaceTargetModId > 0) {
                    if (index in mods.indices) {
                        val oldId = replaceTargetModId
                        val oldLbl = doc.moduleById(oldId)?.label ?: "MOD"
                        val kind = mods[index]
                        pushUndoSnapshot()
                        val res = doc.replaceModuleById(oldId, kind)
                        replaceTargetModId = -1
                        menuKind = MenuKind.NONE
                        if (res != null) {
                            val (newInst, kept) = res
                            dsp.syncFullPatch(doc)
                            focusModuleById(activeDisplay, newInst.id, nowMs, recordBreadcrumb = false)
                            val cabTxt = if (kept == 1) "1 CABLE KEPT" else "$kept CABLES KEPT"
                            setStatus("REPLACED $oldLbl → ${newInst.label} ($cabTxt)", nowMs)
                        }
                    }
                    return
                }
                val targetCase = addTargetCaseIndex.coerceIn(0, doc.cases.lastIndex.coerceAtLeast(0))
                val c = doc.cases.getOrNull(targetCase)
                if (index in mods.indices && c != null) {
                    pushUndoSnapshot()
                    val kind = mods[index]
                    val targetRow = if (addTargetRowIndex >= c.rows.size) {
                        c.rows += RackRow()
                        c.rows.lastIndex
                    } else {
                        addTargetRowIndex.coerceAtLeast(0)
                    }
                    val inst = doc.addModuleToRow(kind, targetCase, targetRow)
                    dsp.syncFullPatch(doc)
                    // Sync viewport to the destination skiff/row cleanly
                    val dstDisplay = if (dualDisplayActive) {
                        viewports.indexOfFirst { it.caseIndex == targetCase && it.mode == ViewportMode.RACK }
                            .takeIf { it >= 0 } ?: 0
                    } else 0
                    val dstVp = viewports[dstDisplay]
                    if (!dualDisplayActive) dstVp.caseIndex = targetCase
                    dstVp.activeRowIndex = targetRow
                    menuKind = MenuKind.NONE
                    setStatus("ADDED ${inst.label} → S${targetCase + 1}·R${targetRow + 1}", nowMs)
                } else if (index == mods.size && c != null) {
                    // Quick "+ BUS·6" shortcut available from any category in +MOD!
                    pushUndoSnapshot()
                    val targetRow = if (addTargetRowIndex >= c.rows.size) {
                        c.rows += RackRow()
                        c.rows.lastIndex
                    } else {
                        addTargetRowIndex.coerceAtLeast(0)
                    }
                    val inst = doc.addModuleToRow(ModuleKind.BUS_6, targetCase, targetRow)
                    dsp.syncFullPatch(doc)
                    val dstDisplay = if (dualDisplayActive) {
                        viewports.indexOfFirst { it.caseIndex == targetCase && it.mode == ViewportMode.RACK }
                            .takeIf { it >= 0 } ?: 0
                    } else 0
                    val dstVp = viewports[dstDisplay]
                    if (!dualDisplayActive) dstVp.caseIndex = targetCase
                    dstVp.activeRowIndex = targetRow
                    menuKind = MenuKind.NONE
                    setStatus("ADDED ${inst.label} → S${targetCase + 1}·R${targetRow + 1} (TAP BANK A-D)", nowMs)
                } else if (index == mods.size + 1) {
                    pushUndoSnapshot()
                    if (c != null) {
                        c.rows += RackRow()
                        addTargetRowIndex = c.rows.lastIndex
                        vp.activeRowIndex = c.rows.lastIndex
                        menuKind = MenuKind.NONE
                        setStatus("ADDED ROW ${c.rows.size} TO ${c.name}", nowMs)
                    }
                } else if (index == mods.size + 2) {
                    pushUndoSnapshot()
                    val id = doc.cases.size
                    doc.cases += RackCase(id, "SKIFF ${id + 1}")
                    addTargetCaseIndex = id
                    addTargetRowIndex = 0
                    vp.caseIndex = id
                    vp.activeRowIndex = 0
                    vp.scrollX = 0; vp.scrollY = 0
                    menuKind = MenuKind.NONE
                    setStatus("ADDED SKIFF ${id + 1}", nowMs)
                }
            }
            MenuKind.PATCHES -> {
                when (patchMenuTab.coerceIn(0, 2)) {
                    0 -> loadFeaturedPreset(index, nowMs)
                    1 -> {
                        if (index in PatchDocument.PREBUILT_SYSTEMS.indices) {
                            loadPrebuiltSystem(index, nowMs)
                        } else if (index == PatchDocument.PREBUILT_SYSTEMS.size) {
                            newBlankPatch(nowMs)
                        }
                    }
                    else -> {
                        val named = storage.listNamedPatches()
                        val nNamed = named.size
                        val slotStart = 1 + nNamed
                        when {
                            index == 0 -> saveNamedPatchQuick(nowMs)
                            index in 1 until slotStart -> loadNamedPatch(named[index - 1], nowMs)
                            index in slotStart until (slotStart + 4) -> loadUserSlot(index - slotStart, nowMs)
                            index in (slotStart + 4) until (slotStart + 8) -> saveUserSlot(index - slotStart - 4, nowMs)
                        }
                    }
                }
            }
            MenuKind.MODULE_EDIT -> {
                val mid = menuTargetModId
                val m = doc.moduleById(mid)
                val lbl = m?.label ?: "MOD"
                val tuneActions = moduleEditTuneActions()
                val hasWide = moduleEditHasWideMode()
                val hasExp = moduleEditHasExpander()
                val wideIdx = if (hasWide) 8 else -1
                val expIdx = if (hasExp) (if (hasWide) 9 else 8) else -1
                val delIdx = 8 + (if (hasWide) 1 else 0) + (if (hasExp) 1 else 0)
                val tuneBase = delIdx + 1
                when {
                    index == 0 -> { pushUndoSnapshot(); doc.moveModuleInRow(mid, -1); setStatus("MOVED $lbl LEFT", nowMs) }
                    index == 1 -> { pushUndoSnapshot(); doc.moveModuleInRow(mid, +1); setStatus("MOVED $lbl RIGHT", nowMs) }
                    index == 2 -> {
                        pushUndoSnapshot()
                        val dst = doc.moveModuleRow(mid, -1)
                        setStatus(if (dst != null) "MOVED $lbl → ROW ${dst + 1}" else "$lbl ALREADY ON TOP ROW", nowMs)
                    }
                    index == 3 -> {
                        pushUndoSnapshot()
                        val dst = doc.moveModuleRow(mid, +1)
                        if (dst != null) {
                            vp.activeRowIndex = dst
                            setStatus("MOVED $lbl → ROW ${dst + 1}", nowMs)
                        }
                    }
                    index == 4 -> {
                        pushUndoSnapshot()
                        val moved = doc.moveModuleToNextSkiff(mid)
                        if (moved != null) {
                            val (dstCaseIdx, dstName) = moved
                            vp.focusTargetId = -1
                            if (!dualDisplayActive) {
                                vp.caseIndex = dstCaseIdx
                                vp.scrollX = 0; vp.scrollY = 0
                            }
                            menuKind = MenuKind.NONE
                            setStatus("MOVED $lbl → $dstName", nowMs)
                        }
                    }
                    index == 5 -> {
                        if (m != null) {
                            replaceTargetModId = mid
                            menuCategory = m.kind.category.ordinal
                            menuKind = MenuKind.ADD_MODULE
                            menuCursor = 0
                            setStatus("REPLACE $lbl · PICK MODULE", nowMs)
                        }
                    }
                    index == 6 -> {
                        if (m != null) {
                            openModuleGuide(m.kind, returnTo = MenuKind.MODULE_EDIT, nowMs = nowMs, wide = m.isWideActive())
                        }
                    }
                    index == 7 -> {
                        if (m != null) {
                            toggleFoldModule(mid, nowMs)
                            menuKind = MenuKind.NONE
                        }
                    }
                    hasWide && index == wideIdx -> {
                        if (m != null) {
                            toggleWideModule(mid, nowMs)
                            menuKind = MenuKind.NONE
                        }
                    }
                    hasExp && index == expIdx -> {
                        if (m != null) {
                            toggleExpandCvModule(mid, nowMs)
                            menuKind = MenuKind.NONE
                        }
                    }
                    index == delIdx -> {
                        pushUndoSnapshot()
                        if (doc.removeModuleById(mid)) {
                            dsp.syncFullPatch(doc)
                            vp.focusTargetId = -1
                            vp.pendingJackId = -1
                            menuKind = MenuKind.NONE
                            setStatus("DELETED $lbl", nowMs)
                        }
                    }
                    index - tuneBase in tuneActions.indices && m != null -> {
                        val act = tuneActions[index - tuneBase]
                        if (m.kind == ModuleKind.CXO_DUAL && index - tuneBase == 2) {
                            val ratios = floatArrayOf(0.5000f, 0.6170f, 0.7000f, 0.3000f)
                            val names = arrayOf("1:1 UNISON", "3:2 FIFTH", "2:1 +1 OCT", "1:2 -1 OCT")
                            val cur = doc.param(mid, 1)
                            val curIdx = ratios.indices.minByOrNull { kotlin.math.abs(ratios[it] - cur) } ?: 0
                            val nextIdx = (curIdx + 1) % ratios.size
                            updateParam(mid, 1, ratios[nextIdx], nowMs)
                            onHapticTick?.invoke(true)
                            setStatus("$lbl MOD → ${names[nextIdx]}", nowMs)
                        } else {
                            for ((pIdx, v) in act.paramUpdates) updateParam(mid, pIdx, v, nowMs)
                            onHapticTick?.invoke(true)
                            setStatus("$lbl ${act.statusMsg}", nowMs)
                            menuKind = MenuKind.NONE
                        }
                    }
                }
            }
            MenuKind.INFO -> {
                if (library) return takeAction(index, nowMs)
                when (index) {
                    0 -> cycleTheme(nowMs)
                    1 -> cycleRackAlign(nowMs)
                    2 -> cycleTouchBarMode(nowMs)
                    3 -> cycleSplitViewMode(nowMs)
                    4 -> cycleKnobLoupeMode(nowMs)
                    5 -> cycleHapticStrength(nowMs)
                    6 -> toggleJackClick(nowMs)
                    7 -> toggleDetents(nowMs)
                    8 -> toggleShowLegacyModules(nowMs)
                    9 -> toggleMasterMute(nowMs)
                    10 -> startFirstPatchTutorial(nowMs)
                    11 -> { menuKind = MenuKind.NONE; undo(nowMs) }
                    12 -> { menuKind = MenuKind.NONE; redo(nowMs) }
                    13 -> { menuKind = MenuKind.NONE; organizeActiveCase(nowMs) }
                    14 -> openLibrary()
                    15 -> onMidi?.invoke()
                    16 -> sceneAction(20, nowMs)
                    17 -> onSample?.invoke(null, false)
                    18 -> {
                        adaptiveRedraw = !adaptiveRedraw
                        storage.saveBoolPref("adaptive_redraw", adaptiveRedraw)
                        setStatus(if (adaptiveRedraw) "IDLE REFRESH 30 FPS" else "FULL REFRESH", nowMs)
                    }
                }
            }
            MenuKind.WELCOME -> {
                when (index) {
                    0 -> {
                        welcomeSeen = true
                        storage.saveBoolPref("welcome_seen", true)
                        loadFeaturedPreset(0, nowMs) // STUDIO DESK JAM!
                    }
                    1 -> startFirstPatchTutorial(nowMs)
                    else -> dismissWelcome(nowMs)
                }
            }
            MenuKind.VALUE_PICKER -> {
                if (index in pickerOptions.indices && pickerModId > 0 && pickerParamIdx >= 0) {
                    updateParam(pickerModId, pickerParamIdx, (index + pickerValueOffset).toFloat(), nowMs)
                    onHapticTick?.invoke(true)
                }
                menuKind = MenuKind.NONE
            }
            MenuKind.MODULE_JUMP, MenuKind.PICK_MODULE_TO_EDIT -> {
                val edit = menuKind == MenuKind.PICK_MODULE_TO_EDIT
                val entry = allModulesForJump().getOrNull(index)
                menuKind = MenuKind.NONE
                if (entry != null) {
                    val (ci, _, mod) = entry
                    var dstDisplay = activeDisplay
                    if (dualDisplayActive) {
                        for (d in 0..1) if (viewports[d].caseIndex == ci) { dstDisplay = d; break }
                    }
                    if (focusModuleById(dstDisplay, mod.id, nowMs, recordBreadcrumb = true) && edit) {
                        openMenu(MenuKind.MODULE_EDIT, nowMs)
                    }
                }
            }
            MenuKind.MODULE_GUIDE -> {
                // Pressing A in MODULE_GUIDE cycles tab (OVERVIEW -> CONTROLS -> JACKS) for fast 1-hand reading!
                guideTab = (guideTab + 1) % 3
                menuCursor = 0
            }
            MenuKind.HELP, MenuKind.NONE -> {}
        }
    }

    // ---- Touch & Pointer Input ---------------------------------------------

    /** True if [ly] falls in the safe aluminum skiff-rail strip between or above 3U rows (guaranteed 1-finger pan handle). */
    private fun isOnSafeSkiffRail(vp: RackViewport, ly: Int): Boolean {
        if (vp.mode != ViewportMode.RACK || vp.rowTops.isEmpty()) return false
        for ((_, ry) in vp.rowTops) {
            if (ly in (ry + 3) until (ry + RackPainter.ROW_HEIGHT_3U - 3)) return false
        }
        return ly >= Cart.HEADER && ly < vp.viewH - Cart.FOOTER
    }

    private fun executeMenuHit(hit: Int, nowMs: Long) {
        val modId = TargetId.modId(hit)
        val sub = TargetId.subIdx(hit)
        when (modId) {
            TargetId.MOD_MENU_CAT -> { menuCategory = sub; menuSearchQuery = ""; menuCursor = 0; menuScrollOffset = -1 }
            TargetId.MOD_MENU_DEST_CASE -> { cycleAddTargetCase(+1, nowMs) }
            TargetId.MOD_MENU_DEST_ROW -> { cycleAddTargetRow(+1, nowMs) }
            TargetId.MOD_MENU_GUIDE_OPEN -> {
                val mods = modulesInMenuCategory()
                val k = mods.getOrNull(sub) ?: mods.getOrNull(menuCursor)
                if (k != null) openModuleGuide(k, returnTo = MenuKind.ADD_MODULE, nowMs = nowMs)
            }
            TargetId.MOD_MENU_GUIDE_TAB -> { guideTab = sub.coerceIn(0, 2); menuCursor = 0; menuScrollOffset = -1 }
            TargetId.MOD_MENU_GUIDE_WIDE -> { toggleGuideWide(nowMs) }
            TargetId.MOD_MENU_GUIDE_ITEM -> { menuCursor = sub }
            TargetId.MOD_MENU_SEARCH_TAG -> {
                val tag = SEARCH_TAGS.getOrNull(sub) ?: ""
                applySearchTag(tag, nowMs)
            }
            TargetId.MOD_MENU_NAMED_DEL -> {
                val named = storage.listNamedPatches()
                named.getOrNull(sub)?.let { deleteNamedPatch(it, nowMs) }
            }
            TargetId.MOD_MENU_SEARCH_BOX -> {
                val prompt = onRequestTextInput
                if (prompt != null) {
                    prompt("FIND MODULE", menuSearchQuery, "Name or tag (e.g. DELAY, LFO, BRK)") { entered ->
                        menuSearchQuery = entered.trim().uppercase().take(18)
                        menuCursor = 0
                        menuScrollOffset = -1
                        setStatus(if (menuSearchQuery.isEmpty()) "FILTER CLEARED" else "FILTER: $menuSearchQuery", nowMs)
                    }
                } else if (menuSearchQuery.isNotEmpty()) {
                    menuSearchQuery = ""
                    menuCursor = 0
                    menuScrollOffset = -1
                    setStatus("FILTER CLEARED", nowMs)
                }
            }
            TargetId.MOD_MENU_PATCH_SHARE -> {
                val share = onSharePatch
                if (share != null) {
                    if (sub == 0) {
                        share(doc.name.ifBlank { "PATCHCART" }, toJson())
                        setStatus("SHARING ${doc.name}", nowMs)
                    } else {
                        val named = storage.listNamedPatches()
                        val nm = named.getOrNull(sub - 1)
                        val raw = if (nm != null) storage.loadNamedPatch(nm) else null
                        if (nm != null && raw != null) {
                            share(nm, raw)
                            setStatus("SHARING $nm", nowMs)
                        }
                    }
                }
            }
            TargetId.MOD_MENU_PATCH_IMPORT -> {
                onImportPatchRequested?.invoke()
            }
            TargetId.MOD_MENU_PATCH_COPY -> {
                if (sub == 0) {
                    copyPatchToClipboard(doc.name.ifBlank { "PATCHCART" }, toShareCode(), nowMs, isCompactCode = true)
                } else {
                    val named = storage.listNamedPatches()
                    val nm = named.getOrNull(sub - 1)
                    val raw = if (nm != null) storage.loadNamedPatch(nm) else null
                    if (nm != null && raw != null) {
                        val parsed = parsePatchDocument(raw)
                        val payload = if (parsed != null) PatchShareCodec.encode(parsed) else raw
                        copyPatchToClipboard(nm, payload, nowMs, isCompactCode = parsed != null)
                    }
                }
            }
            TargetId.MOD_MENU_PATCH_COPY_JSON -> {
                copyPatchToClipboard(doc.name.ifBlank { "PATCHCART" }, toJson(), nowMs, isCompactCode = false)
            }
            TargetId.MOD_MENU_PATCH_PASTE -> {
                pastePatchFromClipboard(nowMs)
            }
            TargetId.MOD_MENU_WAV_SHARE -> {
                if (sub == 4095) return openLibrary()
                diagnostics.wavTakes.getOrNull(sub)?.let { fn ->
                    onShareWavTake?.invoke(fn)
                    setStatus("SHARING $fn", nowMs)
                }
            }
            TargetId.MOD_MENU_WAV_EXPORT -> {
                diagnostics.wavTakes.getOrNull(sub)?.let { fn ->
                    onExportWavTake?.invoke(fn)
                }
            }
            TargetId.MOD_MENU_PATCH_TAB -> {
                patchMenuTab = sub.coerceIn(0, 2)
                menuCursor = 0
                menuScrollOffset = -1
            }
            TargetId.MOD_MENU_ITEM -> {
                if (menuKind == MenuKind.ADD_MODULE && menuCursor != sub && sub in modulesInMenuCategory().indices) {
                    // First tap selects & previews the module's faceplate + blurb; second tap (or Add button) inserts it!
                    menuCursor = sub
                    val k = modulesInMenuCategory()[sub]
                    setStatus("${k.title}: ${k.fullName} (TAP AGAIN TO ${if (replaceTargetModId > 0) "REPLACE" else "ADD"})", nowMs)
                } else {
                    menuCursor = sub
                    executeMenuItem(sub, nowMs)
                }
            }
            TargetId.MOD_MENU_CLOSE -> {
                if (menuKind == MenuKind.WELCOME) {
                    dismissWelcome(nowMs)
                } else if (menuKind == MenuKind.MODULE_GUIDE && guideReturnMenu != MenuKind.NONE) {
                    closeModuleGuideToReturn(nowMs)
                } else {
                    menuKind = MenuKind.NONE
                    replaceTargetModId = -1
                }
            }
            else -> { menuKind = MenuKind.NONE; replaceTargetModId = -1; guideReturnMenu = MenuKind.NONE }
        }
    }

    private fun updateModuleDragTarget(vp: RackViewport, lx: Int, ly: Int, nowMs: Long) {
        val c = doc.cases.getOrNull(vp.caseIndex) ?: return
        if (c.rows.isEmpty()) return

        // Auto-pan horizontally when dragging near the left/right edges of a wide rack
        if (vp.maxScrollX > 0) {
            if (lx < 26 && vp.scrollX > 0) {
                vp.scrollX = (vp.scrollX - 6).coerceAtLeast(0)
            } else if (lx > vp.viewW - 26 && vp.scrollX < vp.maxScrollX) {
                vp.scrollX = (vp.scrollX + 6).coerceAtMost(vp.maxScrollX)
            }
        }

        // Pick closest drawn 3U row vertically
        var bestRow = 0
        var bestRowY = Cart.HEADER + 2
        var bestRowDist = Int.MAX_VALUE
        for ((rIdx, ry) in vp.rowTops) {
            val cy = ry + RackPainter.ROW_HEIGHT_3U / 2
            val d = kotlin.math.abs(ly - cy)
            if (d < bestRowDist) {
                bestRowDist = d
                bestRow = rIdx.coerceIn(0, c.rows.lastIndex)
                bestRowY = ry
            }
        }

        // Pick insertion slot inside bestRow based on horizontal midpoint of each drawn module
        val rowMods = vp.moduleRects.filter { it.rowIdx == bestRow }.sortedBy { it.slotIdx }
        var slot = if (rowMods.isNotEmpty()) rowMods.last().slotIdx + 1 else 0
        var guideX = if (rowMods.isNotEmpty()) rowMods.last().x + rowMods.last().w + 1 else 6
        for (mr in rowMods) {
            if (lx < mr.x + mr.w / 2) {
                slot = mr.slotIdx
                guideX = mr.x - 2
                break
            }
        }

        dragModDropRow = bestRow
        dragModDropSlot = slot
        dragModDropGuideX = guideX.coerceIn(2, (vp.viewW - 3).coerceAtLeast(2))
        dragModDropGuideY = bestRowY
        val lbl = doc.moduleById(dragModId)?.label ?: "MOD"
        touchPillText = "MOVE $lbl → ROW ${bestRow + 1} · #${slot + 1}"
        touchPillX = lx
        touchPillY = (ly - 26).coerceAtLeast(Cart.HEADER + 2)
        touchPillDisplay = vp.displayIndex
    }

    fun onTouchDown(
        displayIndex: Int,
        lx: Int,
        ly: Int,
        physX: Float,
        physY: Float,
        nowMs: Long,
        isTouch: Boolean = true,
    ) {
        // Only the screen displaying the modal has a menu hit map.
        if (menuKind != MenuKind.NONE && displayIndex != activeDisplay) return
        activeDisplay = displayIndex.coerceIn(0, 1)
        val vp = viewports[activeDisplay]
        dragDisplay = activeDisplay
        dragPointerX = lx
        dragPointerY = ly
        touchPillText = ""
        touchPillDisplay = -1

        // Overview mode click jumps primary display camera!
        if (vp.mode == ViewportMode.OVERVIEW && menuKind == MenuKind.NONE &&
            ly in Cart.HEADER until vp.viewH - Cart.FOOTER - (if (showTouchBar()) RackPainter.TOUCH_BAR_H else 0)) {
            viewports[0].scrollX = ((lx - 80) * 2).coerceAtLeast(0)
            setStatus("JUMPED TOP VIEWPORT", nowMs)
            return
        }

        var hit = vp.hits.at(lx, ly)
        if (menuKind != MenuKind.NONE) {
            patchTool = null
            if (hit <= 0 && isTouch) {
                val nearMenu = vp.hits.nearest(lx, ly, maxRadius = 4)
                if (nearMenu > 0) hit = nearMenu
            }
            // Tap-vs-Swipe disambiguation: defer menu item firing until touch UP so dragging scrolls cleanly!
            menuTouchActive = true
            menuTouchPendingHit = hit
            menuTouchOutsideDismiss = (hit <= 0)
            menuTouchStartX = lx
            menuTouchStartY = ly
            menuTouchStartScroll = if (menuScrollOffset >= 0) menuScrollOffset else menuLastComputedStart
            menuTouchDragged = false
            menuTouchSwipedCat = false
            return
        }

        // Top bar & bottom chrome (Touch Bar / Footer) ALWAYS own clicks inside their bounds —
        // never fall through to scrolled-under rack modules, dials, jacks, or panning!
        val bottomChromeH = Cart.FOOTER + if (showTouchBar()) RackPainter.TOUCH_BAR_H else 0
        if (ly < Cart.HEADER || ly >= vp.viewH - bottomChromeH) {
            if (hit > 0 && TargetId.kind(hit) == TargetId.KIND_HEADER && TargetId.modId(hit) == 0) {
                invokeHeaderAction(vp, 0, TargetId.subIdx(hit), nowMs)
            }
            return
        }

        // Touch-Bar PAN mode: chrome buttons (top bar / touch bar / cancel pill) still work,
        // while touching ANYWHERE inside the rack strictly pans without touching knobs, jacks, or buttons!
        if (touchPanMode && vp.mode == ViewportMode.RACK) {
            val isChromeHit = hit > 0 && TargetId.kind(hit) == TargetId.KIND_HEADER &&
                TargetId.subIdx(hit) != TargetId.HDR_MOD_TITLE &&
                TargetId.subIdx(hit) != TargetId.HDR_MOD_UNFOLD
            if (isChromeHit) {
                invokeHeaderAction(vp, TargetId.modId(hit), TargetId.subIdx(hit), nowMs)
                return
            }
            dragPanActive = true
            dragPanStartX = lx
            dragPanStartY = ly
            dragPanStartScrollX = vp.scrollX
            dragPanStartScrollY = vp.scrollY
            return
        }

        // Invisible forgiving touch hitboxes (nearest-center within 8 px on touch only; desktop mouse stays pixel-exact!)
        if (hit <= 0 && isTouch && !isOnSafeSkiffRail(vp, ly)) {
            val near = vp.hits.nearest(lx, ly, maxRadius = 8)
            if (near > 0) {
                val nk = TargetId.kind(near)
                val nSub = TargetId.subIdx(near)
                val isModTitle = nk == TargetId.KIND_HEADER && (nSub == TargetId.HDR_MOD_TITLE || nSub == TargetId.HDR_MOD_UNFOLD)
                if (!isModTitle || kotlin.math.abs(ly - vp.hits.cyOf(near)) <= 7) {
                    hit = near
                }
            }
        }

        if (hit <= 0) {
            // Do NOT clear vp.pendingJackId here! Keep tap-to-patch alive while 1-finger panning;
            // only a stationary tap on empty space (handled in onTouchUp) cancels pendingJackId.
            val bodyRect = vp.moduleRects.lastOrNull { lx in it.x until (it.x + it.w) && ly in it.y until (it.y + it.h) }
            if (bodyRect != null) {
                tapBodyModId = bodyRect.modId
                tapBodyDisplay = activeDisplay
            }
            dragPanActive = true
            dragPanStartX = lx
            dragPanStartY = ly
            dragPanStartScrollX = vp.scrollX
            dragPanStartScrollY = vp.scrollY
            return
        }

        val kind = TargetId.kind(hit)
        val modId = TargetId.modId(hit)
        val sub = TargetId.subIdx(hit)

        // Module title bar / folded spine: quick tap focuses (or unfolds); drag >= 7 px reorders in rack!
        if (kind == TargetId.KIND_HEADER && (sub == TargetId.HDR_MOD_TITLE || sub == TargetId.HDR_MOD_UNFOLD) && modId > 0) {
            dragModPendingId = modId
            dragModPendingWasFolded = (sub == TargetId.HDR_MOD_UNFOLD)
            dragModStartX = lx
            dragModStartY = ly
            return
        }

        if (kind == TargetId.KIND_HEADER) {
            invokeHeaderAction(vp, modId, sub, nowMs)
            return
        }

        vp.focusTargetId = hit
        noteFocusChange(vp, nowMs)
        when (kind) {
            TargetId.KIND_DIAL -> {
                // If in Macro Learn mode, tapping ANY rack dial immediately binds it!
                if (macroLearnIdx >= 0 && modId != TargetId.MOD_MACRO_DIAL && modId != TargetId.MOD_DESK_DIAL && sub < CvExpanderRegistry.CV_ATTEN_BASE) {
                    bindMacroToDial(macroLearnIdx, modId, sub, nowMs)
                    return
                }
                // Touching a fader only picks it up. Keep double-tap reset on the knob.
                macroTrackDrag = if (modId == TargetId.MOD_MACRO_DIAL && vp.mode == ViewportMode.PERFORM &&
                    ly >= vp.macroTrackTop - 8) vp.macroTrackHeight else 0
                dragLogicalY = ly
                if (macroTrackDrag == 0 && lastTapDialTarget == hit && (nowMs - lastTapDialMs) < 320L) {
                    when {
                        modId == TargetId.MOD_MACRO_DIAL -> setMacroValue(sub, 0.5f, nowMs)
                        modId == TargetId.MOD_DESK_DIAL -> resetDeskDial(sub, nowMs)
                        sub >= CvExpanderRegistry.CV_ATTEN_BASE -> {
                            updateCvAtten(modId, sub - CvExpanderRegistry.CV_ATTEN_BASE, CvExpanderRegistry.DEFAULT_ATTEN, nowMs)
                        }
                        else -> {
                            val m = doc.moduleById(modId)
                            if (m != null) {
                                val def = doc.defaultParamsFor(m.kind).getOrNull(sub) ?: 0.5f
                                updateParam(modId, sub, def, nowMs)
                                setStatus("RESET ${m.label} ${ParamFormat.formatParam(m.kind, sub, def)}", nowMs)
                            }
                        }
                    }
                    lastTapDialTarget = -1
                    return
                }
                lastTapDialTarget = if (macroTrackDrag > 0) -1 else hit
                lastTapDialMs = nowMs
                heldAdjust = true
                dragDialTarget = hit
                dragStartX = physX
                dragStartY = physY
                dragStartVal = when {
                    modId == TargetId.MOD_MACRO_DIAL -> doc.macros.getOrNull(sub)?.value ?: 0.5f
                    modId == TargetId.MOD_DESK_DIAL -> getDeskDialValue(sub)
                    sub >= CvExpanderRegistry.CV_ATTEN_BASE -> doc.cvAtten(modId, sub - CvExpanderRegistry.CV_ATTEN_BASE)
                    else -> doc.param(modId, sub)
                }
                if (modId == TargetId.MOD_MACRO_DIAL) {
                    val mk = doc.macros.getOrNull(sub)
                    if (mk != null) {
                        touchPillText = "${mk.name} ${(dragStartVal * 100f).roundToInt()}%"
                        touchPillX = lx
                        touchPillY = (ly - 26).coerceAtLeast(22)
                        touchPillDisplay = activeDisplay
                    }
                } else if (modId == TargetId.MOD_DESK_DIAL) {
                    touchPillText = formatDeskDial(sub, dragStartVal)
                    touchPillX = lx
                    touchPillY = (ly - 26).coerceAtLeast(22)
                    touchPillDisplay = activeDisplay
                } else if (sub >= CvExpanderRegistry.CV_ATTEN_BASE) {
                    val m = doc.moduleById(modId)
                    if (m != null) {
                        val lbl = CvExpanderRegistry.slotLabel(m.kind, sub - CvExpanderRegistry.CV_ATTEN_BASE)
                        val pct = ((dragStartVal - 0.5f) * 200f).roundToInt()
                        touchPillText = "$lbl CV ${if (pct > 0) "+$pct%" else "$pct%"}"
                        touchPillX = lx
                        touchPillY = (ly - 26).coerceAtLeast(22)
                        touchPillDisplay = activeDisplay
                    }
                } else {
                    val m = doc.moduleById(modId)
                    if (m != null) {
                        touchPillText = ParamFormat.formatParam(m.kind, sub, dragStartVal)
                        touchPillX = lx
                        touchPillY = (ly - 26).coerceAtLeast(22)
                        touchPillDisplay = activeDisplay
                    }
                }
            }
            TargetId.KIND_BTN -> invokeButton(modId, sub, nowMs)
            TargetId.KIND_KEY -> {
                if (sub == 99 || sub == 98) {
                    // XY mod pad inside KEYS·1 (sub=99) or 2D vector joystick inside JOY·1 (sub=98)
                    dragPadModId = modId
                    val cx = vp.hits.cxOf(hit); val cy = vp.hits.cyOf(hit)
                    if (sub == 98) {
                        val m = doc.moduleById(modId)
                        val half = when (m?.kind) {
                            ModuleKind.CV_MRPH4 -> if (m.isWideActive()) 54 else 32
                            else -> if (m?.isWideActive() == true) 66 else 44
                        }
                        dragPadX0 = cx - half; dragPadY0 = cy - half; dragPadW = half * 2; dragPadH = half * 2
                    } else {
                        dragPadX0 = cx - 26; dragPadY0 = cy - 22; dragPadW = 52; dragPadH = 44
                    }
                    updatePadTouch(modId, lx, ly, nowMs)
                } else {
                    heldKeyModId = modId
                    updateParam(modId, 0, sub.toFloat(), nowMs)
                    updateParam(modId, 1, 1f, nowMs)
                    setStatus("NOTE +$sub ST", nowMs)
                }
            }
            TargetId.KIND_SEQ_STEP -> {
                val cy = vp.hits.cyOf(hit)
                val m = doc.moduleById(modId)
                when (m?.kind) {
                    ModuleKind.SEQ_DUAL8 -> {
                        val halfH = if (sub < 8) 14 else 13
                        dragStepModId = modId
                        dragStepRowGroup = if (sub < 8) 0 else 1
                        dragStepCenterY = cy
                        dragStepHalfH = halfH
                        val norm = (1f - (ly - (cy - halfH)).toFloat() / (halfH * 2f)).coerceIn(0f, 1f)
                        val pIdx = if (sub < 8) 5 + sub else 13 + (sub - 8)
                        updateParam(modId, pIdx, norm, nowMs)
                    }
                    ModuleKind.MOD_CURV8 -> {
                        val halfH = if (m.isWideActive()) 36 else 30
                        dragStepModId = modId
                        dragStepRowGroup = 0
                        dragStepCenterY = cy
                        dragStepHalfH = halfH
                        val norm = (1f - (ly - (cy - halfH)).toFloat() / (halfH * 2f)).coerceIn(0f, 1f)
                        updateParam(modId, 5 + sub.coerceIn(0, 7), norm, nowMs)
                    }
                    ModuleKind.OSC_HARM8 -> {
                        val halfH = if (m.isWideActive()) 35 else 27
                        dragStepModId = modId
                        dragStepRowGroup = 0
                        dragStepCenterY = cy
                        dragStepHalfH = halfH
                        val norm = (1f - (ly - (cy - halfH)).toFloat() / (halfH * 2f)).coerceIn(0f, 1f)
                        updateParam(modId, 4 + sub.coerceIn(0, 7), norm, nowMs)
                    }
                    else -> {
                        if (ly > cy + 20) {
                            val ng = if (doc.param(modId, 10 + sub) >= 0.5f) 0f else 1f
                            updateParam(modId, 10 + sub, ng, nowMs)
                            setStatus("STEP ${sub + 1} GATE ${if (ng > 0.5f) "ON" else "OFF"}", nowMs)
                        } else {
                            val norm = (1f - (ly - (cy - 26)).toFloat() / 46f).coerceIn(0f, 1f)
                            val semi = (norm * 12f).roundToInt().toFloat()
                            updateParam(modId, 2 + sub, semi, nowMs)
                            setStatus("STEP ${sub + 1}: +${semi.roundToInt()} ST", nowMs)
                        }
                    }
                }
            }
            TargetId.KIND_JACK_IN, TargetId.KIND_JACK_OUT -> {
                describeTarget(hit, nowMs)
                if (vp.pendingJackId > 0) {
                    handleJackAction(vp, hit, nowMs)
                } else {
                    dragCableFromTarget = hit
                    dragCableStartX = lx
                    dragCableStartY = ly
                    dragCableStartScrollX = vp.scrollX
                    dragCableStartScrollY = vp.scrollY
                    lastAutoPanMs = nowMs
                    edgeAutoPanDirX = 0
                    edgeAutoPanDirY = 0
                }
            }
        }
    }

    fun onTouchMove(displayIndex: Int, lx: Int, ly: Int, physX: Float, physY: Float, nowMs: Long) {
        if (displayIndex != dragDisplay) return
        dragPointerX = lx
        dragPointerY = ly
        if (menuTouchActive && menuKind != MenuKind.NONE) {
            val dx = lx - menuTouchStartX
            val dy = ly - menuTouchStartY
            if (!menuTouchSwipedCat && kotlin.math.abs(dx) >= 28 && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.4) {
                if (menuKind == MenuKind.ADD_MODULE) {
                    menuTouchDragged = true
                    menuTouchSwipedCat = true
                    val n = ModuleCategory.entries.size
                    menuCategory = (menuCategory + (if (dx < 0) 1 else -1) + n) % n
                    menuSearchQuery = ""
                    menuCursor = 0
                    menuScrollOffset = -1
                    onHapticTick?.invoke(false)
                    setStatus("CAT: ${ModuleCategory.entries[menuCategory].label}", nowMs)
                    return
                } else if (menuKind == MenuKind.MODULE_GUIDE) {
                    menuTouchDragged = true
                    menuTouchSwipedCat = true
                    guideTab = (guideTab + (if (dx < 0) 1 else -1) + 3) % 3
                    menuCursor = 0
                    menuScrollOffset = -1
                    onHapticTick?.invoke(false)
                    return
                } else if (menuKind == MenuKind.PATCHES) {
                    menuTouchDragged = true
                    menuTouchSwipedCat = true
                    patchMenuTab = (patchMenuTab + (if (dx < 0) 1 else -1) + 3) % 3
                    menuCursor = 0
                    menuScrollOffset = -1
                    onHapticTick?.invoke(false)
                    return
                }
            }
            if (!menuTouchSwipedCat && kotlin.math.abs(dy) >= 7 && kotlin.math.abs(dy) >= kotlin.math.abs(dx)) {
                menuTouchDragged = true
                val stepPx = menuLastRowHeight.coerceAtLeast(12)
                val rowDelta = (-dy) / stepPx
                scrollMenuTo(menuTouchStartScroll + rowDelta)
            }
            return
        }
        if (dragModPendingId > 0) {
            val dist = hypot((lx - dragModStartX).toDouble(), (ly - dragModStartY).toDouble())
            if (dist >= 7.0) {
                if (rackLocked) {
                    // When locked, dragging a title bar safely pans the rack instead of moving the module!
                    val vp = viewports[displayIndex]
                    dragModPendingId = -1
                    dragModPendingWasFolded = false
                    dragPanActive = true
                    dragPanStartX = dragModStartX
                    dragPanStartY = dragModStartY
                    dragPanStartScrollX = vp.scrollX
                    dragPanStartScrollY = vp.scrollY
                    vp.scrollX = (dragPanStartScrollX - (lx - dragPanStartX)).coerceIn(0, vp.maxScrollX)
                    vp.scrollY = (dragPanStartScrollY - (ly - dragPanStartY)).coerceIn(0, vp.maxScrollY)
                    return
                }
                dragModId = dragModPendingId
                dragModPendingId = -1
                onHapticTick?.invoke(false)
                updateModuleDragTarget(viewports[displayIndex], lx, ly, nowMs)
            }
            return
        }
        if (dragModId > 0) {
            updateModuleDragTarget(viewports[displayIndex], lx, ly, nowMs)
            return
        }
        if (dragDialTarget > 0) {
            val modId = TargetId.modId(dragDialTarget)
            val sub = TargetId.subIdx(dragDialTarget)
            val dy = dragStartY - physY
            // Sliding finger horizontally away from knob smoothly engages 3.5x fine-tune!
            val sideDist = kotlin.math.abs(physX - dragStartX)
            val fine = sideDist > 64f
            dialFineActive = fine
            dialSideFineRatio = (sideDist / 64f).coerceIn(0f, 1f)
            dialNotchLabel = ""
            val sens = if (fine) 0.00095f else 0.0032f
            val change = if (macroTrackDrag > 0 && modId == TargetId.MOD_MACRO_DIAL)
                (dragLogicalY - ly).toFloat() / macroTrackDrag * (if (fine) .3f else 1f)
            else dy * sens
            val nv = (dragStartVal + change).coerceIn(0f, 1f)
            if (modId == TargetId.MOD_MACRO_DIAL) {
                setMacroValue(sub, nv, nowMs)
                val mk = doc.macros.getOrNull(sub)
                if (mk != null) {
                    val baseTxt = "${mk.name} ${(nv * 100f).roundToInt()}%"
                    touchPillText = if (fine) "$baseTxt [FINE]" else baseTxt
                    touchPillX = lx
                    touchPillY = (ly - 28).coerceAtLeast(22)
                    touchPillDisplay = displayIndex
                }
            } else if (modId == TargetId.MOD_DESK_DIAL) {
                setDeskDialValue(sub, nv, nowMs)
                val baseTxt = formatDeskDial(sub, nv)
                touchPillText = if (fine) "$baseTxt [FINE]" else baseTxt
                touchPillX = lx
                touchPillY = (ly - 28).coerceAtLeast(22)
                touchPillDisplay = displayIndex
            } else {
                val notch = updateDialWithDetent(modId, sub, nv, fine, nowMs)
                dialNotchLabel = notch?.label ?: ""
                val m = doc.moduleById(modId)
                if (m != null) {
                    val baseTxt = if (sub >= CvExpanderRegistry.CV_ATTEN_BASE) {
                        val realP = sub - CvExpanderRegistry.CV_ATTEN_BASE
                        val lbl = CvExpanderRegistry.slotLabel(m.kind, realP)
                        val pct = ((doc.cvAtten(modId, realP) - 0.5f) * 200f).roundToInt()
                        "$lbl CV ${if (pct > 0) "+$pct%" else "$pct%"}"
                    } else {
                        ParamFormat.formatParam(m.kind, sub, doc.param(modId, sub))
                    }
                    touchPillText = when {
                        notch != null -> "$baseTxt [NOTCH]"
                        fine -> "$baseTxt [FINE]"
                        else -> baseTxt
                    }
                    touchPillX = lx
                    touchPillY = (ly - 28).coerceAtLeast(22)
                    touchPillDisplay = displayIndex
                }
            }
        } else if (dragCableFromTarget > 0) {
            val vp = viewports[displayIndex]
            val targetIn = vp.hits.nearest(lx, ly, 16, TargetId.KIND_JACK_IN, dragCableFromTarget)
            val targetOut = vp.hits.nearest(lx, ly, 16, TargetId.KIND_JACK_OUT, dragCableFromTarget)
            val snap = if (TargetId.kind(dragCableFromTarget) == TargetId.KIND_JACK_OUT) {
                if (targetIn > 0) targetIn else targetOut
            } else {
                if (targetOut > 0) targetOut else targetIn
            }
            if (snap > 0) {
                val sm = doc.moduleById(TargetId.modId(snap))
                val jn = if (sm != null) ParamFormat.jackName(sm.kind, TargetId.subIdx(snap), TargetId.kind(snap) == TargetId.KIND_JACK_OUT) else ""
                touchPillText = "→ ${sm?.label ?: ""} $jn"
                touchPillX = lx
                touchPillY = (ly - 30).coerceAtLeast(22)
                touchPillDisplay = displayIndex
            } else {
                touchPillText = ""
                touchPillDisplay = -1
            }
        } else if (dragPadModId > 0) {
            updatePadTouch(dragPadModId, lx, ly, nowMs)
        } else if (dragStepModId > 0) {
            val vp = viewports[displayIndex]
            val h2 = vp.hits.at(lx, dragStepCenterY)
            if (h2 > 0 && TargetId.kind(h2) == TargetId.KIND_SEQ_STEP && TargetId.modId(h2) == dragStepModId) {
                val sub2 = TargetId.subIdx(h2)
                val norm = (1f - (ly - (dragStepCenterY - dragStepHalfH)).toFloat() / (dragStepHalfH * 2f)).coerceIn(0f, 1f)
                val m = doc.moduleById(dragStepModId)
                when (m?.kind) {
                    ModuleKind.SEQ_DUAL8 -> {
                        val sIdx = sub2 % 8
                        val pIdx = if (dragStepRowGroup == 0) 5 + sIdx else 13 + sIdx
                        updateParam(dragStepModId, pIdx, norm, nowMs)
                    }
                    ModuleKind.MOD_CURV8 -> {
                        updateParam(dragStepModId, 5 + sub2.coerceIn(0, 7), norm, nowMs)
                    }
                    ModuleKind.OSC_HARM8 -> {
                        updateParam(dragStepModId, 4 + sub2.coerceIn(0, 7), norm, nowMs)
                    }
                    else -> {}
                }
            }
        } else if (dragPanActive) {
            val vp = viewports[displayIndex]
            vp.scrollX = (dragPanStartScrollX - (lx - dragPanStartX)).coerceIn(0, vp.maxScrollX)
            vp.scrollY = (dragPanStartScrollY - (ly - dragPanStartY)).coerceIn(0, vp.maxScrollY)
        }
    }

    /** A window losing touch ownership must not confirm the row underneath the finger. */
    fun onTouchCancel(displayIndex: Int, nowMs: Long) {
        if (displayIndex != dragDisplay) return
        cancelActiveTouchDrags()
        onButtonAUp(nowMs)
        dragDisplay = -1
    }

    fun onTouchUp(displayIndex: Int, lx: Int, ly: Int, nowMs: Long) {
        if (displayIndex != dragDisplay) return
        val vp = viewports[displayIndex]
        touchPillText = ""
        touchPillDisplay = -1
        if (menuTouchActive) {
            val wasDragged = menuTouchDragged
            val pendingHit = menuTouchPendingHit
            val outside = menuTouchOutsideDismiss
            menuTouchActive = false
            menuTouchPendingHit = -1
            menuTouchOutsideDismiss = false
            menuTouchDragged = false
            menuTouchSwipedCat = false
            if (!wasDragged && menuKind != MenuKind.NONE) {
                if (outside || pendingHit <= 0) {
                    if (menuKind == MenuKind.WELCOME) {
                        dismissWelcome(nowMs)
                    } else if (menuKind == MenuKind.MODULE_GUIDE && guideReturnMenu != MenuKind.NONE) {
                        menuKind = guideReturnMenu
                        guideReturnMenu = MenuKind.NONE
                        menuScrollOffset = -1
                    } else {
                        menuKind = MenuKind.NONE
                        replaceTargetModId = -1
                    }
                } else {
                    executeMenuHit(pendingHit, nowMs)
                }
            }
            dragDisplay = -1
            return
        }
        if (dragModId > 0) {
            val mid = dragModId
            val dstRow = dragModDropRow
            val dstSlot = dragModDropSlot
            dragModId = -1
            dragModDropRow = -1
            dragModDropSlot = -1
            if (dstRow >= 0 && dstSlot >= 0) {
                val snap = toJson()
                if (doc.moveModuleToSlot(mid, vp.caseIndex, dstRow, dstSlot)) {
                    undoStack.addLast(snap)
                    if (undoStack.size > 20) undoStack.removeFirst()
                    redoStack.clear()
                    vp.activeRowIndex = dstRow
                    onHapticTick?.invoke(true)
                    val lbl = doc.moduleById(mid)?.label ?: "MOD"
                    setStatus("MOVED $lbl → ROW ${dstRow + 1}", nowMs)
                }
            }
            dragDisplay = -1
            return
        }
        if (dragModPendingId > 0) {
            val mid = dragModPendingId
            val wasFolded = dragModPendingWasFolded
            dragModPendingId = -1
            dragModPendingWasFolded = false
            if (wasFolded) {
                toggleFoldModule(mid, nowMs)
            } else {
                focusModuleById(displayIndex, mid, nowMs, recordBreadcrumb = true)
                val lbl = doc.moduleById(mid)?.label ?: "MOD"
                setStatus("FOCUS $lbl", nowMs, "$lbl · Drag title to move · Hold/Right-click to Edit")
            }
            dragDisplay = -1
            return
        }
        if (dragDialTarget > 0) {
            dragDialTarget = -1
            heldAdjust = false
            dialFineActive = false
            dialSideFineRatio = 0f
            dialNotchLabel = ""
        }
        if (dragPanActive) {
            dragPanActive = false
            val dist = hypot((lx - dragPanStartX).toDouble(), (ly - dragPanStartY).toDouble())
            if (dist < 6.0 && !touchPanMode) {
                if (vp.pendingJackId > 0) {
                    vp.pendingJackId = -1
                    setStatus("PATCH CANCELLED", nowMs)
                } else if (tapBodyModId > 0 && tapBodyDisplay == displayIndex) {
                    focusModuleById(displayIndex, tapBodyModId, nowMs, recordBreadcrumb = true)
                }
            }
            tapBodyModId = -1
            tapBodyDisplay = -1
        }
        if (dragPadModId > 0) dragPadModId = -1
        if (dragStepModId > 0) dragStepModId = -1
        if (heldKeyModId > 0) {
            updateParam(heldKeyModId, 1, 0f, nowMs)
            heldKeyModId = -1
        }
        if (dragCableFromTarget > 0) {
            val fromId = dragCableFromTarget
            dragCableFromTarget = -1
            edgeAutoPanDirX = 0
            edgeAutoPanDirY = 0
            val dist = hypot((lx - dragCableStartX).toDouble(), (ly - dragCableStartY).toDouble())
            val scrolledDuringDrag = vp.scrollX != dragCableStartScrollX || vp.scrollY != dragCableStartScrollY
            if (dist < 6.0 && !scrolledDuringDrag) {
                vp.pendingJackId = fromId
                setStatus("PICKED JACK · PAN & TAP TARGET", nowMs)
            } else {
                val snapRadius = if (isTouchDevice) 22 else 16
                val targetIn = vp.hits.nearest(lx, ly, snapRadius, TargetId.KIND_JACK_IN, fromId)
                val targetOut = vp.hits.nearest(lx, ly, snapRadius, TargetId.KIND_JACK_OUT, fromId)
                val target = if (TargetId.kind(fromId) == TargetId.KIND_JACK_OUT) {
                    if (targetIn > 0) targetIn else targetOut
                } else {
                    if (targetOut > 0) targetOut else targetIn
                }
                if (target > 0) connectJacks(fromId, target, nowMs) else setStatus("CABLE DROPPED", nowMs)
            }
        }
        dragDisplay = -1
    }

    private fun updatePadTouch(modId: Int, lx: Int, ly: Int, nowMs: Long) {
        var nx = ((lx - dragPadX0).toFloat() / dragPadW).coerceIn(0f, 1f)
        var ny = (1f - (ly - dragPadY0).toFloat() / dragPadH).coerceIn(0f, 1f)
        val m = doc.moduleById(modId)
        if (m?.kind == ModuleKind.JOY_AXIS) {
            // Optional gentle center detent on the 2D Joystick Axis Generator
            if (detentsEnabled && kotlin.math.abs(nx - 0.5f) < 0.035f && kotlin.math.abs(ny - 0.5f) < 0.035f) {
                if (kotlin.math.abs(doc.param(modId, 0) - 0.5f) > 0.01f || kotlin.math.abs(doc.param(modId, 1) - 0.5f) > 0.01f) {
                    onHapticTick?.invoke(false)
                }
                nx = 0.5f; ny = 0.5f
            }
            doc.setParam(modId, 0, nx); dsp.setParam(modId, 0, nx)
            doc.setParam(modId, 1, ny); dsp.setParam(modId, 1, ny)
            val px = ((nx - 0.5f) * 200f).roundToInt()
            val py = ((ny - 0.5f) * 200f).roundToInt()
            setStatus("JOY X:$px% Y:$py%", nowMs, "JOY·1 Vector X:$px% Y:$py%")
        } else if (m?.kind == ModuleKind.CV_MRPH4) {
            val my = (1f - ny).coerceIn(0f, 1f) // 0=North (top), 1=South (bottom)
            doc.setParam(modId, 0, nx); dsp.setParam(modId, 0, nx)
            doc.setParam(modId, 1, my); dsp.setParam(modId, 1, my)
            val xp = (nx * 100f).roundToInt()
            val yp = (my * 100f).roundToInt()
            setStatus("MRPH X:$xp% Y:$yp%", nowMs, "MRPH·4 Morph Pad X:$xp% Y:$yp%")
        } else {
            doc.setParam(modId, 4, nx); dsp.setParam(modId, 4, nx)
            doc.setParam(modId, 5, ny); dsp.setParam(modId, 5, ny)
            setStatus("XY: ${(nx * 100).roundToInt()} / ${(ny * 100).roundToInt()}", nowMs)
        }
    }

    // ---- Patch Mutations & Module Buttons ----------------------------------

    private fun invokeHeaderAction(vp: RackViewport, modId: Int, sub: Int, nowMs: Long) {
        when {
            sub == TargetId.HDR_ADD -> openMenu(MenuKind.ADD_MODULE, nowMs)
            sub == TargetId.HDR_PATCH -> openMenu(MenuKind.PATCHES, nowMs)
            sub == TargetId.HDR_EDIT -> openMenu(MenuKind.MODULE_EDIT, nowMs)
            sub == TargetId.HDR_ZOOM -> cycleZoom(activeDisplay, nowMs)
            sub == TargetId.HDR_HELP -> openMenu(MenuKind.HELP, nowMs)
            sub == TargetId.HDR_INFO -> openMenu(MenuKind.INFO, nowMs)
            sub == TargetId.HDR_CABLES -> cycleCables(nowMs)
            sub == TargetId.HDR_UNDO -> undo(nowMs)
            sub == TargetId.HDR_REDO -> redo(nowMs)
            sub == TargetId.HDR_NEXT_SKIFF -> switchDisplayOrCase(nowMs)
            sub == TargetId.HDR_PERF -> togglePerformMode(activeDisplay, nowMs)
            sub == TargetId.HDR_DESK -> toggleDeskMode(activeDisplay, nowMs)
            sub == TargetId.HDR_MUTE || sub == TargetId.HDR_DECK_MUTE -> toggleMasterMute(nowMs)
            sub == TargetId.HDR_LOCK -> toggleRackLock(nowMs)
            sub == TargetId.HDR_PAN_MODE -> toggleTouchPanMode(nowMs)
            sub == TargetId.HDR_ORGANIZE -> organizeActiveCase(nowMs)
            sub == TargetId.HDR_TUTORIAL_SKIP -> skipTutorial(nowMs)
            sub == TargetId.HDR_CANCEL_PATCH -> {
                vp.pendingJackId = -1
                setStatus("PATCH CANCELLED", nowMs)
            }
            sub == TargetId.HDR_CANCEL_BIND -> {
                macroLearnIdx = -1
                setStatus("MACRO BIND CANCELLED", nowMs)
            }
            sub == TargetId.HDR_MOD_TITLE && modId > 0 -> {
                menuTargetModId = modId
                menuKind = MenuKind.MODULE_EDIT
                menuCursor = 0
                setStatus("EDIT ${doc.moduleById(modId)?.label ?: "MOD"}", nowMs)
            }
            sub == TargetId.HDR_MOD_UNFOLD && modId > 0 -> {
                toggleFoldModule(modId, nowMs)
            }
            sub >= TargetId.HDR_TAB_BASE -> {
                val ci = (sub - TargetId.HDR_TAB_BASE).coerceIn(0, doc.cases.lastIndex)
                vp.caseIndex = ci; vp.scrollX = 0; vp.scrollY = 0
                vp.focusTargetId = -1; vp.pendingJackId = -1
                setStatus("VIEW: ${doc.cases[ci].name}", nowMs)
            }
        }
    }

    fun updateParam(modId: Int, paramIdx: Int, value: Float, nowMs: Long) {
        if (doc.moduleById(modId)?.kind == ModuleKind.REC_WAV && paramIdx == 0 && value >= 0.5f) {
            if (anotherRecorder(modId)) return setStatus("RECORDER BUSY", nowMs)
            pendingTakePatch = toJson()
        }
        doc.setParam(modId, paramIdx, value)
        dsp.setParam(modId, paramIdx, value)
        markFlash(modId, paramIdx, nowMs)
        val m = doc.moduleById(modId)
        if (m != null && m.kind != ModuleKind.KEYS_PAD) {
            val (short, med, full) = ParamFormat.statusTiers(m.label, m.kind, paramIdx, value)
            setStatus(short, nowMs, med, full)
        }
        checkTutorialProgressOnParam(modId, paramIdx, nowMs)
    }

    private fun invokeButton(modId: Int, sub: Int, nowMs: Long) {
        if (modId == TargetId.MOD_SCENE) return sceneAction(sub, nowMs)
        if (modId == TargetId.MOD_MACRO_BIND) {
            if (sub in 30..35) {
                val i = sub - 30
                if (learnCC == i) {
                    learnCC = -1
                    ccMap[i] = -1
                    storage.saveStringPref("cc_$i", "-1")
                    setStatus("CC CLEARED", nowMs)
                } else {
                    for (j in 0 until 512) if (dsp.liveEvent(false) == 0) break
                    learnCC = i
                    setStatus("MOVE A MIDI CC FOR M${i+1}", nowMs)
                }
                return
            }
            if (sub in 0..5) {
                macroLearnIdx = sub
                if (!dualDisplayActive) {
                    viewports[activeDisplay].mode = ViewportMode.RACK
                } else {
                    activeDisplay = 0
                }
                setStatus("BIND M${sub + 1}: TAP ANY DIAL IN RACK", nowMs)
            } else if (sub in 10..15) {
                val idx = sub - 10
                val mk = doc.macros.getOrNull(idx)
                if (mk != null) {
                    mk.bindings.clear()
                    mk.name = "MACRO ${idx + 1}"
                    setStatus("CLEARED M${idx + 1} BINDINGS", nowMs)
                }
            } else if (sub in 20..25) {
                // Toggle INVERTED range (swaps min <-> max on all bindings of this macro!)
                val idx = sub - 20
                val mk = doc.macros.getOrNull(idx)
                if (mk != null && mk.bindings.isNotEmpty()) {
                    for (bi in mk.bindings.indices) {
                        val b = mk.bindings[bi]
                        mk.bindings[bi] = b.copy(min = b.max, max = b.min)
                    }
                    setMacroValue(idx, mk.value, nowMs)
                    val inv = mk.bindings.first().min > mk.bindings.first().max
                    setStatus("M${idx + 1} (${mk.name}) ${if (inv) "INVERTED" else "NORMAL"}", nowMs)
                }
            }
            return
        }
        if (modId == TargetId.MOD_PERF_PAD) {
            val pad = collectPerfPads().getOrNull(sub) ?: return
            val nv = if (doc.param(pad.modId, pad.paramIdx) >= 0.5f) 0f else 1f
            updateParam(pad.modId, pad.paramIdx, nv, nowMs)
            if (doc.moduleById(pad.modId)?.kind == ModuleKind.MIC_ENV) syncMicFromDoc()
            setStatus("${pad.label} ${pad.subLabel}: ${if (nv >= 0.5f) "ON" else "OFF"}", nowMs)
            return
        }
        if (modId == TargetId.MOD_DESK_BTN) {
            doc.desk.ensureSize()
            val ch = sub / 16
            val btn = sub % 16
            if (ch == 16) {
                when (btn) {
                    4 -> {
                        if (!doc.desk.recArm && anotherRecorder(0)) return setStatus("RECORDER BUSY", nowMs)
                        if (!doc.desk.recArm) pendingTakePatch = toJson()
                        doc.desk.recArm = !doc.desk.recArm
                        dsp.setDeskMasterParam(4, if (doc.desk.recArm) 1f else 0f)
                        setStatus(if (doc.desk.recArm) "DESK REC: ARMED (24-BIT WAV)" else "DESK REC: STOPPED", nowMs)
                    }
                    5 -> {
                        if (!doc.desk.recArm) return setStatus("DESK NOT RECORDING", nowMs)
                        doc.desk.recArm = false
                        dsp.setDeskMasterParam(4, 0f)
                        doc.desk.recSaveCounter++
                        dsp.setDeskMasterParam(5, doc.desk.recSaveCounter.toFloat())
                        setStatus("SAVING DESK TAKE", nowMs)
                    }
                    12 -> {
                        doc.desk.visibleChannels = (doc.desk.visibleChannels + 4).coerceAtMost(16)
                        setStatus("DESK EXPANDED TO ${doc.desk.visibleChannels} CHANNELS", nowMs)
                    }
                    13 -> {
                        doc.desk.visibleChannels = (doc.desk.visibleChannels - 4).coerceAtLeast(4)
                        setStatus("DESK COMPACTED TO ${doc.desk.visibleChannels} CHANNELS", nowMs)
                    }
                }
            } else if (ch in 0..15) {
                val strip = doc.desk.channels[ch]
                val lbl = deskChannelLabel(ch)
                when (btn) {
                    2 -> {
                        strip.mute = !strip.mute
                        dsp.setDeskChannelParam(ch, 2, if (strip.mute) 1f else 0f)
                        setStatus("$lbl ${if (strip.mute) "MUTED" else "UNMUTED"}", nowMs)
                    }
                    3 -> {
                        strip.solo = !strip.solo
                        dsp.setDeskChannelParam(ch, 3, if (strip.solo) 1f else 0f)
                        setStatus("$lbl SOLO ${if (strip.solo) "ON" else "OFF"}", nowMs)
                    }
                    10 -> {
                        val evenCh = ch and 1.inv()
                        val st = doc.desk.channels[evenCh]
                        st.stereoLink = !st.stereoLink
                        dsp.setDeskChannelParam(evenCh, 10, if (st.stereoLink) 1f else 0f)
                        setStatus("CH ${evenCh + 1}-${evenCh + 2} STEREO LINK ${if (st.stereoLink) "ON" else "OFF"}", nowMs)
                    }
                }
            }
            return
        }
        val m = doc.moduleById(modId) ?: return
        if (m.kind in livePanels) {
            when {
                sub == LOAD_WAV -> onSample?.invoke(null, m.kind == ModuleKind.FX_IR)
                m.kind == ModuleKind.CV_SCENE && sub == 1 -> {
                    heldKeyModId = modId
                    updateParam(modId, 1, 1f, nowMs)
                }
                liveButton(m.kind, sub) -> {
                    val next = if (m.params[sub] < .5f) 1f else 0f
                    updateParam(modId, sub, next, nowMs)
                    setStatus("${m.label} ${livePanels.getValue(m.kind).controls[sub]} ${liveValue(m.kind, sub, next)}", nowMs)
                }
            }
            return
        }
        when (m.kind) {
            ModuleKind.BUS_6 -> {
                val next = ((doc.param(modId, 0).roundToInt() + 1) % 4).toFloat()
                updateParam(modId, 0, next, nowMs)
                val labels = arrayOf("BANK A (B1-B6)", "BANK B (B7-B12)", "BANK C (B13-B18)", "BANK D (B19-B24)")
                setStatus("${m.label} ${labels[next.toInt()]}", nowMs)
            }
            ModuleKind.VCO_COMPLEX -> {
                updateParam(modId, 2, sub.toFloat(), nowMs)
                setStatus("${m.label} WAVE: ${arrayOf("SAW", "TRI", "PLS")[sub.coerceIn(0, 2)]}", nowMs)
            }
            ModuleKind.VCF_SVF -> {
                updateParam(modId, 3, sub.toFloat(), nowMs)
                setStatus("${m.label} MODE: ${arrayOf("LP", "BP", "HP")[sub.coerceIn(0, 2)]}", nowMs)
            }
            ModuleKind.ENV_FUNC -> {
                if (sub == 0) {
                    val nv = if (doc.param(modId, 2) >= 0.5f) 0f else 1f
                    updateParam(modId, 2, nv, nowMs)
                } else {
                    // Manual PING button to kickstart one-shot / Krell feedback loops!
                    val next = doc.param(modId, 4) + 1f
                    updateParam(modId, 4, next, nowMs)
                    setStatus("${m.label} PING!", nowMs, "${m.label} PING · Triggered manual cycle")
                }
            }
            ModuleKind.LFO_NOISE -> {
                val next = ((doc.param(modId, 2).roundToInt() + 1) % 5).toFloat()
                updateParam(modId, 2, next, nowMs)
                setStatus("${m.label} SHAPE: ${arrayOf("SINE", "TRI", "SAW", "SQR", "S&H")[next.toInt()]}", nowMs)
            }
            ModuleKind.SEQ_8 -> {
                if (sub in 10..17) {
                    val step = sub - 10
                    val nv = if (doc.param(modId, 10 + step) >= 0.5f) 0f else 1f
                    updateParam(modId, 10 + step, nv, nowMs)
                    setStatus("STEP ${step + 1} GATE ${if (nv > 0.5f) "ON" else "OFF"}", nowMs)
                } else {
                    val nv = if (doc.param(modId, 1) >= 0.5f) 0f else 1f
                    updateParam(modId, 1, nv, nowMs)
                    setStatus("${m.label} ${if (nv > 0.5f) "RUNNING" else "STOPPED"}", nowMs)
                }
            }
            ModuleKind.VCA_MIX -> {
                val nv = if (doc.param(modId, 4) >= 0.5f) 0f else 1f
                updateParam(modId, 4, nv, nowMs)
                setStatus("${m.label} ${if (nv > 0.5f) "EXP" else "LIN"} VCA", nowMs)
            }
            ModuleKind.KEYS_PAD -> {
                val cur = doc.param(modId, 2).roundToInt()
                val nv = (cur + if (sub == 0) -1 else 1).coerceIn(-2, 2).toFloat()
                updateParam(modId, 2, nv, nowMs)
                setStatus("KEYS OCT ${nv.roundToInt() + 4}", nowMs)
            }
            ModuleKind.REC_WAV -> {
                if (sub == 0) {
                    val nv = if (doc.param(modId, 0) >= 0.5f) 0f else 1f
                    updateParam(modId, 0, nv, nowMs)
                    if (doc.param(modId, 0) == nv) setStatus(if (nv > 0.5f) "RECORDING 24-BIT WAV" else "SAVING WAV TAKE", nowMs)
                } else {
                    updateParam(modId, 0, 0f, nowMs)
                    updateParam(modId, 1, doc.param(modId, 1) + 1f, nowMs)
                    setStatus("SAVING WAV TAKE", nowMs)
                }
            }
            ModuleKind.VCO_TZFM -> {
                updateParam(modId, 2, sub.toFloat(), nowMs)
                setStatus("${m.label} ${arrayOf("SIN", "SAW", "PLS")[sub.coerceIn(0, 2)]}", nowMs)
            }
            ModuleKind.VCF_LADDER -> {
                val nv = if (doc.param(modId, 3) >= 0.5f) 0f else 1f
                updateParam(modId, 3, nv, nowMs)
                setStatus("${m.label} ${if (nv > 0.5f) "PHASER" else "LADDER 24DB"}", nowMs)
            }
            ModuleKind.REV_SPRING -> {
                val nv = if (doc.param(modId, 3) >= 0.5f) 0f else 1f
                updateParam(modId, 3, nv, nowMs)
                setStatus("${m.label} ${if (nv > 0.5f) "SPACE" else "SPRING"}", nowMs)
            }
            ModuleKind.CLK_LOGIC -> {
                val nv = if (doc.param(modId, 2) >= 0.5f) 0f else 1f
                updateParam(modId, 2, nv, nowMs)
                setStatus("${m.label} LOGIC: ${if (nv > 0.5f) "XOR" else "AND"}", nowMs)
            }
            ModuleKind.A151_SWITCH -> {
                val next = ((doc.param(modId, 0).roundToInt() + 1) % 3).toFloat()
                updateParam(modId, 0, next, nowMs)
                setStatus("SW·4 STEPS: ${next.toInt() + 2}", nowMs)
            }
            ModuleKind.A156_QUANT -> {
                if (sub == 0) {
                    val next = ((doc.param(modId, 0).roundToInt() + 1) % ParamFormat.WAVE6_SCALES.size).toFloat()
                    updateParam(modId, 0, next, nowMs)
                    setStatus("QNT·2: ${ParamFormat.SCALE_FULL_NAMES[next.toInt()]}", nowMs)
                } else {
                    val next = ((doc.param(modId, 1).roundToInt() + 1) % 12).toFloat()
                    updateParam(modId, 1, next, nowMs)
                    val notes = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
                    setStatus("QNT·2 ROOT: ${notes[next.toInt()]}", nowMs)
                }
            }
            ModuleKind.ADD_PREC -> {
                when (sub) {
                    0 -> {
                        val nv = (doc.param(modId, 0).roundToInt() - 1).coerceIn(-3, 3).toFloat()
                        updateParam(modId, 0, nv, nowMs)
                    }
                    1 -> {
                        val nv = (doc.param(modId, 0).roundToInt() + 1).coerceIn(-3, 3).toFloat()
                        updateParam(modId, 0, nv, nowMs)
                    }
                    in 2..5 -> {
                        val nv = if (doc.param(modId, sub) >= 0.5f) 0f else 1f
                        updateParam(modId, sub, nv, nowMs)
                    }
                }
            }
            ModuleKind.SW_MULT -> {
                if (sub in 0..4) {
                    val nv = if (doc.param(modId, sub) >= 0.5f) 0f else 1f
                    updateParam(modId, sub, nv, nowMs)
                }
            }
            ModuleKind.LFSR_REG -> {
                val next = ((doc.param(modId, 3).roundToInt() + 1) % 4).toFloat()
                updateParam(modId, 3, next, nowMs)
            }
            ModuleKind.CXO_DUAL -> {
                val nv = if (doc.param(modId, 5) >= 0.5f) 0f else 1f
                updateParam(modId, 5, nv, nowMs)
            }
            ModuleKind.LPG_DUAL -> {
                val pIdx = if (sub == 0) 2 else 5
                val next = ((doc.param(modId, pIdx).roundToInt() + 1) % 3).toFloat()
                updateParam(modId, pIdx, next, nowMs)
            }
            ModuleKind.QAD_ENV -> {
                val pIdx = if (sub == 0) 8 else 9
                val nv = if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f
                updateParam(modId, pIdx, nv, nowMs)
            }
            ModuleKind.SCOP_CRT -> {
                val pIdx = if (sub == 0) 2 else 3
                val nv = if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f
                updateParam(modId, pIdx, nv, nowMs)
            }
            ModuleKind.MIC_ENV -> {
                val nv = if (doc.param(modId, 4) >= 0.5f) 0f else 1f
                updateParam(modId, 4, nv, nowMs)
                syncMicFromDoc()
            }
            ModuleKind.MIX_4 -> {
                if (sub in 0..3) {
                    val nv = if (doc.param(modId, 8 + sub) >= 0.5f) 0f else 1f
                    updateParam(modId, 8 + sub, nv, nowMs)
                }
            }
            ModuleKind.NOIS_SH -> {
                val nv = if (doc.param(modId, 3) >= 0.5f) 0f else 1f
                updateParam(modId, 3, nv, nowMs)
            }
            ModuleKind.XFAD_2 -> {
                val nv = if (doc.param(modId, 2) >= 0.5f) 0f else 1f
                updateParam(modId, 2, nv, nowMs)
            }
            ModuleKind.VCF_JUNE -> {
                if (sub == 0) {
                    val next = ((doc.param(modId, 3).roundToInt() + 1) % 4).toFloat()
                    updateParam(modId, 3, next, nowMs)
                } else {
                    val next = ((doc.param(modId, 4).roundToInt() + 1) % 3).toFloat()
                    updateParam(modId, 4, next, nowMs)
                }
            }
            ModuleKind.PLL_SYNC -> {
                if (sub == 0) {
                    val nv = if (doc.param(modId, 3) >= 0.5f) 0f else 1f
                    updateParam(modId, 3, nv, nowMs)
                } else {
                    val next = ((doc.param(modId, 4).roundToInt() + 1) % 3).toFloat()
                    updateParam(modId, 4, next, nowMs)
                }
            }
            ModuleKind.PHS_VC -> {
                val next = ((doc.param(modId, 3).roundToInt() + 1) % 3).toFloat()
                updateParam(modId, 3, next, nowMs)
            }
            ModuleKind.JOY_AXIS -> {
                if (sub == 0) {
                    val rec = if (doc.param(modId, 2) >= 0.5f) 0f else 1f
                    updateParam(modId, 2, rec, nowMs)
                    if (rec < 0.5f) updateParam(modId, 3, 1f, nowMs) // finishing REC auto-starts LOOP!
                } else {
                    val loop = if (doc.param(modId, 3) >= 0.5f) 0f else 1f
                    updateParam(modId, 3, loop, nowMs)
                }
            }
            ModuleKind.ALIS_OSC -> {
                val next = ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat()
                updateParam(modId, 4, next, nowMs)
            }
            ModuleKind.WOBL_LFO -> {
                val next = ((doc.param(modId, 3).roundToInt() + 1) % 5).toFloat()
                updateParam(modId, 3, next, nowMs)
            }
            ModuleKind.SLOP_2 -> {
                val pIdx = if (sub == 0) 2 else 5
                val nv = if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f
                updateParam(modId, pIdx, nv, nowMs)
            }
            ModuleKind.BRST_1 -> {
                updateParam(modId, 4, doc.param(modId, 4) + 1f, nowMs)
                setStatus("${m.label} BURST!", nowMs)
            }
            ModuleKind.TUN_1 -> {
                val nv = if (doc.param(modId, 0) >= 0.5f) 0f else 1f
                updateParam(modId, 0, nv, nowMs)
            }
            ModuleKind.VOX_PLUK -> {
                val next = ((doc.param(modId, 5).roundToInt() + 1) % 4).toFloat()
                updateParam(modId, 5, next, nowMs)
            }
            ModuleKind.VOX_ACID -> {
                val nv = if (doc.param(modId, 6) >= 0.5f) 0f else 1f
                updateParam(modId, 6, nv, nowMs)
            }
            ModuleKind.VOX_BELL -> {
                val next = ((doc.param(modId, 1).roundToInt() + 1) % 8).toFloat()
                updateParam(modId, 1, next, nowMs)
            }
            ModuleKind.VOX_DRON -> {
                val next = ((doc.param(modId, 1).roundToInt() + 1) % 8).toFloat()
                updateParam(modId, 1, next, nowMs)
            }
            ModuleKind.VOX_CHIP -> {
                if (sub == 0) {
                    val next = ((doc.param(modId, 1).roundToInt() + 1) % 4).toFloat()
                    updateParam(modId, 1, next, nowMs)
                } else {
                    val next = ((doc.param(modId, 2).roundToInt() + 1) % 6).toFloat()
                    updateParam(modId, 2, next, nowMs)
                }
            }
            ModuleKind.DRM_ZAP -> {
                val next = ((doc.param(modId, 5).roundToInt() + 1) % 3).toFloat()
                updateParam(modId, 5, next, nowMs)
            }
            ModuleKind.SEQ_DUAL8 -> when (sub) {
                0 -> updateParam(modId, 1, if (doc.param(modId, 1) >= 0.5f) 0f else 1f, nowMs)
                1 -> {
                    val cur = doc.param(modId, 2).roundToInt().coerceIn(1, 8)
                    val next = if (cur >= 8) 1 else cur + 1
                    updateParam(modId, 2, next.toFloat(), nowMs)
                }
                2 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 5).toFloat(), nowMs)
                3 -> {
                    val cur = doc.param(modId, 29).roundToInt().coerceIn(1, 8)
                    val next = if (cur >= 8) 1 else cur + 1
                    updateParam(modId, 29, next.toFloat(), nowMs)
                }
                4 -> updateParam(modId, 30, ((doc.param(modId, 30).roundToInt() + 1) % 4).toFloat(), nowMs)
                5 -> updateParam(modId, 32, if (doc.param(modId, 32) >= 0.5f) 0f else 1f, nowMs)
                6 -> {
                    updateParam(modId, 33, if (doc.param(modId, 33) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("${m.label} STEP +1", nowMs)
                }
                7 -> {
                    updateParam(modId, 34, if (doc.param(modId, 34) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("${m.label} RESET TO FIRST", nowMs)
                }
                in 10..17 -> {
                    val pIdx = 21 + (sub - 10)
                    updateParam(modId, pIdx, ((doc.param(modId, pIdx).roundToInt() + 1) % 3).toFloat(), nowMs)
                }
                20 -> updateParam(modId, 35, if (doc.param(modId, 35) >= 0.5f) 0f else 1f, nowMs)
                21 -> updateParam(modId, 36, if (doc.param(modId, 36) >= 0.5f) 0f else 1f, nowMs)
                22 -> {
                    updateParam(modId, 43, if (doc.param(modId, 43) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("${m.label} ROW B STEP +1", nowMs)
                }
                23 -> {
                    updateParam(modId, 44, if (doc.param(modId, 44) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("${m.label} ROW B RESET", nowMs)
                }
                24 -> {
                    val cur = doc.param(modId, 37).roundToInt().coerceIn(1, 8)
                    updateParam(modId, 37, (if (cur >= 8) 1 else cur + 1).toFloat(), nowMs)
                }
                25 -> {
                    val cur = doc.param(modId, 38).roundToInt().coerceIn(1, 8)
                    updateParam(modId, 38, (if (cur >= 8) 1 else cur + 1).toFloat(), nowMs)
                }
                26 -> updateParam(modId, 39, ((doc.param(modId, 39).roundToInt() + 1) % 5).toFloat(), nowMs)
                27 -> updateParam(modId, 40, ((doc.param(modId, 40).roundToInt() + 1) % 4).toFloat(), nowMs)
            }
            ModuleKind.SEQ_GRID8 -> {
                val pageMode = doc.param(modId, 19).roundToInt().coerceIn(0, 2)
                val wide16 = pageMode == 2
                val page = if (pageMode == 1) 1 else 0
                when {
                    sub == 0 -> updateParam(modId, 18, if (doc.param(modId, 18) >= 0.5f) 0f else 1f, nowMs)
                    sub == 1 -> {
                        val next = ((pageMode + 1) % 3).toFloat()
                        m.wide = (next.toInt() == 2)
                        updateParam(modId, 19, next, nowMs)
                        val lbl = arrayOf("STEPS 1-8", "STEPS 9-16", "ALL 16 WIDE")[next.toInt()]
                        setStatus("${m.label}: $lbl", nowMs)
                    }
                    sub == 2 -> {
                        // Rotate all 8 channels +1 step within their individual lengths!
                        for (ch in 0 until 8) {
                            val pat = doc.param(modId, ch).roundToInt().coerceAtLeast(0)
                            val len = doc.param(modId, 9 + ch).roundToInt().coerceIn(1, 16)
                            var rotated = 0
                            for (b in 0 until len) {
                                if ((pat and (1 shl b)) != 0) rotated = rotated or (1 shl ((b + 1) % len))
                            }
                            updateParam(modId, ch, rotated.toFloat(), nowMs)
                        }
                        setStatus("${m.label} ROTATED +1 STEP", nowMs)
                    }
                    sub == 3 -> {
                        // Musical polyrhythmic fill across active page (or all 16 steps in WIDE mode!)
                        val fills = intArrayOf(0x1111, 0x1010, 0xAAAA, 0x4484, 0x2492, 0x0842, 0x8020, 0x0101)
                        val shift = ((nowMs / 97L) % 8L).toInt()
                        for (ch in 0 until 8) {
                            val cur = doc.param(modId, ch).roundToInt().coerceAtLeast(0)
                            val nextPat = if (wide16) {
                                fills[(ch + shift) % 8]
                            } else {
                                val keepMask = if (page == 0) 0xFF00 else 0x00FF
                                val pageBits = ((fills[(ch + shift) % 8] shr (if (page == 0) 0 else 8)) and 0xFF) shl (page * 8)
                                (cur and keepMask) or pageBits
                            }
                            updateParam(modId, ch, nextPat.toFloat(), nowMs)
                        }
                        setStatus("${m.label} GENERATED FILL (${if (wide16) "1-16" else "PG ${page + 1}"})", nowMs)
                    }
                    sub == 4 -> {
                        for (ch in 0 until 8) {
                            val cur = doc.param(modId, ch).roundToInt().coerceAtLeast(0)
                            val nextPat = if (wide16) 0 else (cur and (if (page == 0) 0xFF00 else 0x00FF))
                            updateParam(modId, ch, nextPat.toFloat(), nowMs)
                        }
                        setStatus("${m.label} CLEARED STEPS ${if (wide16) "1-16" else if (page == 0) "1-8" else "9-16"}", nowMs)
                    }
                    sub in 20..27 -> {
                        val ch = sub - 20
                        val mask = doc.param(modId, 8).roundToInt().coerceAtLeast(0)
                        val nextMask = mask xor (1 shl ch)
                        updateParam(modId, 8, nextMask.toFloat(), nowMs)
                        val muted = (nextMask and (1 shl ch)) != 0
                        setStatus("${m.label} CH${ch + 1} ${if (muted) "MUTED" else "LIVE"}", nowMs)
                    }
                    sub in 30..37 -> {
                        val ch = sub - 30
                        val quickLens = intArrayOf(16, 12, 8, 7, 5, 4)
                        val cur = doc.param(modId, 9 + ch).roundToInt()
                        val idx = quickLens.indexOf(cur)
                        val next = quickLens[if (idx < 0) 0 else (idx + 1) % quickLens.size]
                        updateParam(modId, 9 + ch, next.toFloat(), nowMs)
                    }
                    sub in 100..227 -> {
                        val rel = sub - 100
                        val cols = if (wide16) 16 else 8
                        val ch = rel / cols
                        val col = rel % cols
                        if (ch in 0 until 8) {
                            val bit = if (wide16) col else (page * 8 + col)
                            val pat = doc.param(modId, ch).roundToInt().coerceAtLeast(0)
                            val nextPat = pat xor (1 shl bit)
                            updateParam(modId, ch, nextPat.toFloat(), nowMs)
                            val on = (nextPat and (1 shl bit)) != 0
                            setStatus("${m.label} CH${ch + 1} STP ${bit + 1} ${if (on) "ON" else "OFF"}", nowMs)
                        }
                    }
                }
            }
            ModuleKind.SEQ_CART4 -> when (sub) {
                0 -> updateParam(modId, 16, ((doc.param(modId, 16).roundToInt() + 1) % 4).toFloat(), nowMs)
                1 -> updateParam(modId, 17, ((doc.param(modId, 17).roundToInt() + 1) % ParamFormat.WAVE6_SCALES.size).toFloat(), nowMs)
                2 -> {
                    var seed = (nowMs xor (modId.toLong() * 2654435761L)).toInt()
                    for (i in 0 until 16) {
                        seed = seed * 1664525 + 1013904223
                        val semi = ((seed ushr 16) % 19).toFloat()
                        updateParam(modId, i, semi, nowMs)
                    }
                    setStatus("${m.label} RANDOMIZED 4×4 MATRIX", nowMs)
                }
                in 10..25 -> {
                    val cell = sub - 10
                    val next = ((doc.param(modId, cell).roundToInt() + 2) % 25).toFloat()
                    updateParam(modId, cell, next, nowMs)
                }
            }
            ModuleKind.SEQ_TURG1 -> when (sub) {
                0 -> updateParam(modId, 1, ((doc.param(modId, 1).roundToInt() + 1) % 7).toFloat(), nowMs)
                1 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % ParamFormat.WAVE6_SCALES.size).toFloat(), nowMs)
            }
            ModuleKind.CLK_POLY6 -> when (sub) {
                0 -> updateParam(modId, 1, if (doc.param(modId, 1) >= 0.5f) 0f else 1f, nowMs)
                1 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 5).toFloat(), nowMs)
                in 10..15 -> {
                    val pIdx = 4 + (sub - 10)
                    updateParam(modId, pIdx, ((doc.param(modId, pIdx).roundToInt() + 1) % 13).toFloat(), nowMs)
                }
                in 20..25 -> {
                    val pIdx = 10 + (sub - 20)
                    updateParam(modId, pIdx, if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f, nowMs)
                }
            }
            ModuleKind.CV_PROG4 -> when (sub) {
                0 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 4).toFloat(), nowMs)
                in 10..13 -> {
                    val pIdx = 2 + (sub - 10)
                    updateParam(modId, pIdx, ((doc.param(modId, pIdx).roundToInt() + 1) % 12).toFloat(), nowMs)
                }
                in 20..23 -> {
                    val pIdx = 6 + (sub - 20)
                    updateParam(modId, pIdx, ((doc.param(modId, pIdx).roundToInt() + 1) % 6).toFloat(), nowMs)
                }
            }
            ModuleKind.CV_CHRD3 -> when (sub) {
                0 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % ParamFormat.WAVE6_SCALES.size).toFloat(), nowMs)
                1 -> updateParam(modId, 1, ((doc.param(modId, 1).roundToInt() + 1) % 12).toFloat(), nowMs)
                2 -> updateParam(modId, 2, ((doc.param(modId, 2).roundToInt() + 1) % 5).toFloat(), nowMs)
                3 -> updateParam(modId, 3, if (doc.param(modId, 3) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.SEQ_MARK1 -> when (sub) {
                0 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % ParamFormat.WAVE6_SCALES.size).toFloat(), nowMs)
                1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 12).toFloat(), nowMs)
            }
            ModuleKind.CLK_SWNG4 -> when (sub) {
                0 -> updateParam(modId, 1, if (doc.param(modId, 1) >= 0.5f) 0f else 1f, nowMs)
                1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 5).toFloat(), nowMs)
            }
            ModuleKind.MOD_QUADL -> when (sub) {
                0 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 4).toFloat(), nowMs)
                1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
                2 -> updateParam(modId, 5, if (doc.param(modId, 5) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.MOD_CURV8 -> when (sub) {
                0 -> updateParam(modId, 2, if (doc.param(modId, 2) >= 0.5f) 0f else 1f, nowMs)
                1 -> updateParam(modId, 3, if (doc.param(modId, 3) >= 0.5f) 0f else 1f, nowMs)
                2 -> {
                    val cur = doc.param(modId, 4).roundToInt().coerceIn(1, 8)
                    updateParam(modId, 4, (if (cur >= 8) 1 else cur + 1).toFloat(), nowMs)
                }
            }
            ModuleKind.CV_SH2 -> {
                val pIdx = if (sub == 0) 1 else 3
                updateParam(modId, pIdx, if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.OSC_FDIV2 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.CV_ALU8 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 6).toFloat(), nowMs)
            ModuleKind.FX_RAIN8 -> when {
                sub == 0 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 6).toFloat(), nowMs)
                sub == 1 -> updateParam(modId, 6, ((doc.param(modId, 6).roundToInt() + 1) % 7).toFloat(), nowMs)
                sub == 2 -> updateParam(modId, 7, ((doc.param(modId, 7).roundToInt() + 1) % 3).toFloat(), nowMs)
                sub in 10..15 -> updateParam(modId, 5, (sub - 10).toFloat(), nowMs) // Wide direct pattern select
                sub in 20..22 -> updateParam(modId, 7, (sub - 20).toFloat(), nowMs) // Wide direct ECHO/COMB/FRZ
                sub in 30..36 -> updateParam(modId, 6, (sub - 30).toFloat(), nowMs) // Wide direct 2..8 taps
            }
            ModuleKind.FX_CLUD1 -> updateParam(modId, 5, if (doc.param(modId, 5) >= 0.5f) 0f else 1f, nowMs)
            ModuleKind.FX_GRAN1 -> updateParam(modId, 5, if (doc.param(modId, 5) >= 0.5f) 0f else 1f, nowMs)
            ModuleKind.VOX_RESO3 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.MOD_CHAO1 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.FX_TAPE3 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.PLAY_DSK4 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 5).toFloat(), nowMs)
            ModuleKind.ENV_FUNC4 -> {
                val pIdx = if (sub == 0) 3 else 7
                updateParam(modId, pIdx, if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.ENV_MSEG1 -> updateParam(modId, 6, ((doc.param(modId, 6).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.FX_DYN2 -> when (sub) {
                0, 1, 2 -> {
                    val pIdx = 5 + sub
                    updateParam(modId, pIdx, if (doc.param(modId, pIdx) >= 0.5f) 0f else 1f, nowMs)
                }
            }
            ModuleKind.OSC_WAVE1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 8).toFloat(), nowMs)
            ModuleKind.FX_DRIV1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
            ModuleKind.FX_FLNG1 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 4).toFloat(), nowMs)
            ModuleKind.DRM_BRK8 -> when {
                sub == 0 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 6).toFloat(), nowMs)
                sub == 1 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
                sub == 2 -> updateParam(modId, 7, if (doc.param(modId, 7) >= 0.5f) 0f else 1f, nowMs)
                sub in 10..15 -> updateParam(modId, 5, (sub - 10).toFloat(), nowMs) // Wide direct break kit pills
            }
            ModuleKind.MOD_OCTA8 -> when (sub) {
                0 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 6).toFloat(), nowMs)
                1 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.OSC_PD1 -> when (sub) {
                0 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 7).toFloat(), nowMs)
                1 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.OSC_PHAS2 -> when (sub) {
                0 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
                1 -> updateParam(modId, 7, if (doc.param(modId, 7) >= 0.5f) 0f else 1f, nowMs)
            }
            // Wave 10 (v1.1.0)
            ModuleKind.SEQ_STAG8 -> when {
                sub == 0 -> updateParam(modId, 24, ((doc.param(modId, 24).roundToInt() + 1) % 16).toFloat(), nowMs)
                sub == 1 -> updateParam(modId, 26, ((doc.param(modId, 26).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub == 2 -> updateParam(modId, 27, (doc.param(modId, 27).roundToInt() % 8 + 1).toFloat(), nowMs)
                sub == 3 -> {
                    val stg = doc.param(modId, 31).roundToInt().coerceIn(0, 7)
                    updateParam(modId, 8 + stg, (doc.param(modId, 8 + stg).roundToInt() % 8 + 1).toFloat(), nowMs)
                }
                sub == 4 -> {
                    val stg = doc.param(modId, 31).roundToInt().coerceIn(0, 7)
                    updateParam(modId, 16 + stg, ((doc.param(modId, 16 + stg).roundToInt() + 1) % 6).toFloat(), nowMs)
                }
                sub in 10..17 -> updateParam(modId, 31, (sub - 10).toFloat(), nowMs)
                sub in 20..27 -> {
                    val stg = sub - 20
                    updateParam(modId, 8 + stg, (doc.param(modId, 8 + stg).roundToInt() % 8 + 1).toFloat(), nowMs)
                }
                sub in 30..37 -> {
                    val stg = sub - 30
                    updateParam(modId, 16 + stg, ((doc.param(modId, 16 + stg).roundToInt() + 1) % 6).toFloat(), nowMs)
                }
            }
            ModuleKind.SEQ_DICE1 -> when (sub) {
                0 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 16).toFloat(), nowMs)
                1 -> updateParam(modId, 2, if (doc.param(modId, 2) >= 0.5f) 0f else 1f, nowMs)
                2 -> updateParam(modId, 3, if (doc.param(modId, 3) >= 0.5f) 0f else 1f, nowMs)
                3 -> {
                    updateParam(modId, 9, if (doc.param(modId, 9) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("DICE·1 ROLLED FRESH DICE!", nowMs)
                }
                4 -> {
                    val cur = doc.param(modId, 8).roundToInt()
                    val next = when { cur < 8 -> 8; cur < 12 -> 12; cur < 16 -> 16; else -> 4 }
                    updateParam(modId, 8, next.toFloat(), nowMs)
                }
            }
            ModuleKind.OSC_QVCO4 -> when (sub) {
                0 -> updateParam(modId, 1, ((doc.param(modId, 1).roundToInt() + 1) % 4).toFloat(), nowMs)
                1 -> updateParam(modId, 2, ((doc.param(modId, 2).roundToInt() + 1) % 4).toFloat(), nowMs)
            }
            ModuleKind.CV_VOIC4 -> when (sub) {
                0 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 16).toFloat(), nowMs)
                1 -> updateParam(modId, 1, ((doc.param(modId, 1).roundToInt() + 1) % 12).toFloat(), nowMs)
                2 -> updateParam(modId, 2, ((doc.param(modId, 2).roundToInt() + 1) % 8).toFloat(), nowMs)
                3 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 4).toFloat(), nowMs)
                4 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
                5 -> updateParam(modId, 8, if (doc.param(modId, 8) >= 0.5f) 0f else 1f, nowMs)
                6 -> updateParam(modId, 9, if (doc.param(modId, 9) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.MOD_WOGL1 -> when (sub) {
                0 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 3).toFloat(), nowMs)
                1 -> updateParam(modId, 7, if (doc.param(modId, 7) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.VOX_CENT3 -> when (sub) {
                0 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 8).toFloat(), nowMs)
                1 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.PLAY_ESP1 -> when (sub) {
                0 -> updateParam(modId, 8, if (doc.param(modId, 8) >= 0.5f) 0f else 1f, nowMs)
            }
            ModuleKind.FX_LOOP4 -> when {
                sub == 0 -> updateParam(modId, 0, ((doc.param(modId, 0).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub == 1 -> updateParam(modId, 1, if (doc.param(modId, 1) >= 0.5f) 0f else 1f, nowMs)
                sub == 2 -> updateParam(modId, 6, ((doc.param(modId, 6).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub == 3 -> {
                    updateParam(modId, 7, if (doc.param(modId, 7) >= 0.5f) 0f else 1f, nowMs)
                    val trk = doc.param(modId, 0).roundToInt().coerceIn(0, 3) + 1
                    setStatus("LOOP·4 CLEARED TRACK $trk", nowMs)
                }
                sub == 4 -> updateParam(modId, 24, if (doc.param(modId, 24) >= 0.5f) 0f else 1f, nowMs)
                sub == 5 -> {
                    val trk = doc.param(modId, 0).roundToInt().coerceIn(0, 3)
                    updateParam(modId, 16 + trk, if (doc.param(modId, 16 + trk) >= 0.5f) 0f else 1f, nowMs)
                }
                sub in 10..13 -> updateParam(modId, 0, (sub - 10).toFloat(), nowMs)
                sub in 20..23 -> {
                    val trk = sub - 20
                    updateParam(modId, 16 + trk, if (doc.param(modId, 16 + trk) >= 0.5f) 0f else 1f, nowMs)
                }
            }
            // Wave 11 (v1.2.0-dev)
            ModuleKind.CV_MRPH4 -> when {
                sub == 0 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 3).toFloat(), nowMs)
                sub == 1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub == 2 -> {
                    updateParam(modId, 5, if (doc.param(modId, 5) >= 0.5f) 0f else 1f, nowMs)
                    val ci = doc.param(modId, 4).roundToInt().coerceIn(0, 3)
                    val cn = arrayOf("NW", "NE", "SW", "SE")[ci]
                    setStatus("MRPH·4 RANDOMIZED $cn CORNER", nowMs)
                }
                sub in 10..13 -> updateParam(modId, 4, (sub - 10).toFloat(), nowMs)
            }
            ModuleKind.SEQ_PROB4 -> when {
                sub == 0 -> updateParam(modId, 1, if (doc.param(modId, 1) >= 0.5f) 0f else 1f, nowMs)
                sub == 1 -> updateParam(modId, 2, ((doc.param(modId, 2).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub == 2 -> updateParam(modId, 3, ((doc.param(modId, 3).roundToInt() + 1) % 16).toFloat(), nowMs)
                sub == 3 -> {
                    val cur = doc.param(modId, 5).roundToInt().coerceIn(1, 8)
                    updateParam(modId, 5, (if (cur >= 8) 1 else cur + 1).toFloat(), nowMs)
                }
                sub == 4 -> {
                    updateParam(modId, 15, if (doc.param(modId, 15) >= 0.5f) 0f else 1f, nowMs)
                    setStatus("PROB·4 REROLLED 4×8 MATRIX", nowMs)
                }
                sub == 5 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
                sub in 10..13 -> updateParam(modId, 2, (sub - 10).toFloat(), nowMs)
                sub in 20..23 -> {
                    val bit = 1 shl (sub - 20)
                    val curMask = doc.param(modId, 14).roundToInt().coerceIn(0, 15)
                    val nextMask = curMask xor bit
                    updateParam(modId, 14, nextMask.toFloat(), nowMs)
                    val muted = (nextMask and bit) != 0
                    setStatus("PROB·4 LANE ${sub - 19}: ${if (muted) "MUTE" else "ON"}", nowMs)
                }
                sub in 30..33 -> updateParam(modId, 4, (sub - 30).toFloat(), nowMs)
            }
            ModuleKind.VCF_OTA2 -> when (sub) {
                0 -> updateParam(modId, 3, if (doc.param(modId, 3) >= 0.5f) 0f else 1f, nowMs)
                1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 3).toFloat(), nowMs)
            }
            ModuleKind.MOD_CP3 -> updateParam(modId, 6, ((doc.param(modId, 6).roundToInt() + 1) % 3).toFloat(), nowMs)
            ModuleKind.OSC_RING2 -> when (sub) {
                0 -> updateParam(modId, 1, ((doc.param(modId, 1).roundToInt() + 1) % 4).toFloat(), nowMs)
                1 -> updateParam(modId, 4, ((doc.param(modId, 4).roundToInt() + 1) % 4).toFloat(), nowMs)
                2 -> updateParam(modId, 5, ((doc.param(modId, 5).roundToInt() + 1) % 4).toFloat(), nowMs)
                3 -> updateParam(modId, 6, if (doc.param(modId, 6) >= 0.5f) 0f else 1f, nowMs)
                4 -> updateParam(modId, 9, if (doc.param(modId, 9) >= 0.5f) 0f else 1f, nowMs)
            }
            else -> {}
        }
    }

    private fun handleJackAction(vp: RackViewport, targetId: Int, nowMs: Long) {
        val pending = vp.pendingJackId
        if (pending <= 0) {
            vp.pendingJackId = targetId
            setStatus("PICKED JACK · SELECT TARGET", nowMs)
            return
        }
        vp.pendingJackId = -1
        if (pending == targetId) {
            unplugJack(TargetId.modId(targetId), TargetId.subIdx(targetId), TargetId.kind(targetId) == TargetId.KIND_JACK_OUT, nowMs)
        } else {
            connectJacks(pending, targetId, nowMs)
        }
    }

    private fun connectJacks(a: Int, b: Int, nowMs: Long) {
        val aOut = TargetId.kind(a) == TargetId.KIND_JACK_OUT
        val bOut = TargetId.kind(b) == TargetId.KIND_JACK_OUT
        if (aOut == bOut) {
            setStatus("CONNECT AN OUT TO AN IN", nowMs)
            return
        }
        val outId = if (aOut) a else b
        val inId = if (aOut) b else a
        val fm = TargetId.modId(outId); val fp = TargetId.subIdx(outId)
        val tm = TargetId.modId(inId);  val tp = TargetId.subIdx(inId)

        val existing = doc.cables.indexOfFirst { it.fromModule == fm && it.fromPort == fp && it.toModule == tm && it.toPort == tp }
        if (existing >= 0) {
            pushUndoSnapshot()
            val removed = doc.cables.removeAt(existing)
            dsp.removeCable(removed.id)
            if (jackClickEnabled) dsp.triggerJackClick(false)
            setStatus("UNPLUGGED CABLE", nowMs)
            return
        }
        pushUndoSnapshot()
        val lane = doc.moduleById(fm)?.kind?.accentLane ?: 0
        val cable = PatchCable(doc.nextCableId++, fm, fp, tm, tp, lane)
        doc.cables += cable
        dsp.addCable(cable)
        if (jackClickEnabled) dsp.triggerJackClick(true)
        setStatus("PATCHED ${doc.moduleById(fm)?.label ?: fm} → ${doc.moduleById(tm)?.label ?: tm}", nowMs)
        checkTutorialProgressOnCable(fm, tm, nowMs)
    }

    private fun unplugJack(modId: Int, portIdx: Int, isOutput: Boolean, nowMs: Long) {
        val idx = doc.cables.indexOfLast {
            if (isOutput) it.fromModule == modId && it.fromPort == portIdx
            else it.toModule == modId && it.toPort == portIdx
        }
        if (idx >= 0) {
            pushUndoSnapshot()
            val removed = doc.cables.removeAt(idx)
            dsp.removeCable(removed.id)
            if (jackClickEnabled) dsp.triggerJackClick(false)
            setStatus("UNPLUGGED ${doc.moduleById(modId)?.label ?: modId}", nowMs)
        }
    }

    fun copyPatchToClipboard(name: String, payload: String, nowMs: Long, isCompactCode: Boolean = true): Boolean {
        val cb = onCopyToClipboard
        if (cb == null) {
            setStatus("CLIPBOARD UNAVAILABLE", nowMs)
            return false
        }
        val ok = cb(name, payload)
        if (ok) {
            onHapticTick?.invoke(false)
            val kindLbl = if (isCompactCode) "CODE" else "JSON"
            setStatus("COPIED $kindLbl (${payload.length} CH)", nowMs, "COPIED $name $kindLbl TO CLIPBOARD (${payload.length} CHARS)")
        } else {
            setStatus("CLIPBOARD COPY FAILED", nowMs)
        }
        return ok
    }

    fun pastePatchFromClipboard(nowMs: Long): Boolean {
        val raw = onReadFromClipboard?.invoke()?.trim()
        if (raw.isNullOrEmpty()) {
            setStatus("CLIPBOARD EMPTY", nowMs)
            return false
        }
        val ok = loadJson(raw, nowMs)
        if (ok) {
            menuKind = MenuKind.NONE
            onHapticTick?.invoke(true)
            setStatus("PASTED PATCH: ${doc.name}", nowMs)
        } else {
            setStatus("CLIPBOARD HAS NO VALID PATCH", nowMs)
        }
        return ok
    }

    fun organizeActiveCase(nowMs: Long): RackOrganizer.OrganizeResult {
        val vp = activeViewport()
        val ci = vp.caseIndex.coerceIn(0, doc.cases.lastIndex.coerceAtLeast(0))
        val c = doc.cases.getOrNull(ci) ?: return RackOrganizer.OrganizeResult(false, 0, 0, 0, 0, emptyList())
        val res = RackOrganizer.computeOptimalLayout(doc, ci)
        if (!res.changed) {
            setStatus("RACK ALREADY OPTIMAL", nowMs, "ORGN · RACK ALREADY OPTIMIZED FOR SHORTEST CABLES")
            return res
        }
        pushUndoSnapshot()
        for (ri in c.rows.indices) {
            c.rows[ri].moduleIds.clear()
            c.rows[ri].moduleIds.addAll(res.newRows.getOrElse(ri) { emptyList() })
        }
        onHapticTick?.invoke(true)
        val msg = if (res.beforeWirePx > 0 && res.afterWirePx < res.beforeWirePx) {
            val pct = (((res.beforeWirePx - res.afterWirePx) * 100f) / res.beforeWirePx).roundToInt()
            "ORGN: WIRE -$pct% (${res.beforeWirePx}→${res.afterWirePx}PX)"
        } else {
            "ORGN: SORTED SIGNAL FLOW"
        }
        setStatus(msg, nowMs, "$msg · UNDO (L2+X / CTRL+Z) TO REVERT")
        return res
    }

    private fun describeTarget(id: Int, nowMs: Long) {
        val modId = TargetId.modId(id)
        val sub = TargetId.subIdx(id)
        if (modId == TargetId.MOD_MACRO_DIAL) {
            val mk = doc.macros.getOrNull(sub) ?: return
            setStatus("${mk.name}: ${(mk.value * 100f).roundToInt()}% (${mk.bindings.size}×)", nowMs)
            return
        }
        if (modId == TargetId.MOD_SCENE) {
            setStatus(when(sub) {
                0 -> "TOGGLE PADS / SCENES"
                in 1..4 -> "RECALL S${sceneBank*4+sub}"
                in 5..8 -> "STORE S${sceneBank*4+sub-4} · UNDO AVAILABLE"
                9 -> "MACRO FADE TIME"
                10 -> "RECALL NOW · MIDI BAR · LOCAL BPM"
                11 -> "RESET LOCAL BAR ORIGIN"
                18 -> "INCLUDE DESK MUTES"
                19 -> "SWITCH SCENE BANK"
                20 -> "STOP MIDI AND RELEASE NOTES"
                else -> "INCLUDE M${sub-11} IN RECALL"
            }, nowMs)
            return
        }
        if (modId == TargetId.MOD_PERF_PAD) {
            val pad = collectPerfPads().getOrNull(sub) ?: return
            val on = doc.param(pad.modId, pad.paramIdx) >= 0.5f
            setStatus("${pad.label} ${pad.subLabel}: ${if (on) "ON" else "OFF"}", nowMs)
            return
        }
        if (modId == TargetId.MOD_MACRO_BIND) {
            setStatus(
                when {
                    sub >= 30 -> "LEARN MIDI CC · PRESS AGAIN TO CLEAR"
                    sub >= 20 -> "INVERT MACRO ${sub - 19} RANGE"
                    sub >= 10 -> "CLEAR MACRO ${sub - 9}"
                    else -> "BIND MACRO ${sub + 1} TO ANY DIAL"
                },
                nowMs,
            )
            return
        }
        if (modId == TargetId.MOD_DESK_DIAL) {
            val txt = formatDeskDial(sub, getDeskDialValue(sub))
            setStatus(txt, nowMs, "$txt · Double-tap to reset")
            return
        }
        if (modId == TargetId.MOD_DESK_BTN) {
            val ch = sub / 16
            val btn = sub % 16
            val msg = if (ch == 16) when (btn) {
                4 -> if (doc.desk.recArm) "DESK REC ON · Tap to stop" else "DESK REC · Arm 24-bit stereo WAV"
                5 -> "DESK SAVE · Finalize & save WAV take"
                12 -> "EXPAND DESK +4 CHANNELS (up to 16)"
                13 -> "COMPACT DESK -4 CHANNELS (down to 4)"
                else -> "DESK MASTER"
            } else {
                val lbl = deskChannelLabel(ch)
                when (btn) {
                    2 -> "$lbl MUTE · Tap to toggle"
                    3 -> "$lbl SOLO · Tap to isolate channel"
                    10 -> "CH ${ch + 1}-${ch + 2} STEREO LINK"
                    else -> lbl
                }
            }
            setStatus(msg, nowMs)
            return
        }
        if (TargetId.kind(id) == TargetId.KIND_HEADER) {
            val lbl = when {
                sub == TargetId.HDR_ADD -> "+MOD · Add modules, rows, or skiffs"
                sub == TargetId.HDR_PATCH -> "PATCH · Blank patch, presets & save slots"
                sub == TargetId.HDR_EDIT -> "EDIT · Move or delete focused module"
                sub == TargetId.HDR_PERF -> "MACR · Macro dials & live switchboard"
                sub == TargetId.HDR_DESK -> "DESK · 16-Ch Mixing Console, 3-Band EQ, Comp & WAV Rec (F4)"
                sub == TargetId.HDR_MUTE || sub == TargetId.HDR_DECK_MUTE -> if (masterMuted) "MUTE ON · Tap or L3 to unmute audio" else "MUTE · Kill all sound output (L3)"
                sub == TargetId.HDR_ORGANIZE -> "ORGN · Auto-arrange modules for shortest cables & signal flow (Undoable)"
                sub == TargetId.HDR_ZOOM -> "ZOOM · Step integer pixel magnification"
                sub == TargetId.HDR_INFO -> "CONF · Theme, Align, Haptics, Audio & WAV takes"
                sub == TargetId.HDR_HELP -> "HELP · Keybinds & touch gestures"
                sub == TargetId.HDR_LOCK -> if (rackLocked) "UNLOCK RACK" else "LOCK RACK"
                sub >= TargetId.HDR_TAB_BASE -> "SKIFF ${sub - TargetId.HDR_TAB_BASE + 1} · Switch skiff"
                sub == TargetId.HDR_MOD_TITLE -> "${doc.moduleById(modId)?.label ?: "MOD"} · Press A to Edit, Fold, Replace or View Guide"
                sub == TargetId.HDR_MOD_UNFOLD -> "${doc.moduleById(modId)?.label ?: "MOD"} (FOLDED) · Press A / Tap to Unfold"
                else -> "HEADER ACTION"
            }
            setStatus(lbl.substringBefore(" · "), nowMs, lbl, lbl)
            return
        }
        val m = doc.moduleById(modId) ?: return
        when (TargetId.kind(id)) {
            TargetId.KIND_DIAL -> {
                if (sub >= CvExpanderRegistry.CV_ATTEN_BASE) {
                    val realP = sub - CvExpanderRegistry.CV_ATTEN_BASE
                    val lbl = CvExpanderRegistry.slotLabel(m.kind, realP)
                    val pct = ((doc.cvAtten(modId, realP) - 0.5f) * 200f).roundToInt()
                    val pStr = if (pct > 0) "+$pct%" else "$pct%"
                    setStatus("${m.label} $lbl CV $pStr", nowMs, "${m.label} $lbl CV Attenuverter ($pStr) · Bipolar depth")
                } else {
                    val (short, med, full) = ParamFormat.statusTiers(m.label, m.kind, sub, doc.param(modId, sub))
                    setStatus(short, nowMs, med, full)
                }
            }
            TargetId.KIND_BTN -> {
                if (m.kind == ModuleKind.SEQ_8 && sub in 10..17) {
                    val step = sub - 10
                    val on = doc.param(modId, 10 + step) >= 0.5f
                    setStatus("STEP ${step + 1} GATE ${if (on) "ON" else "OFF"}", nowMs, "STEP ${step + 1} GATE ${if (on) "ON" else "OFF"} · Press A to toggle")
                } else if (m.kind == ModuleKind.SEQ_GRID8 && sub in 100..163) {
                    val page = if (doc.param(modId, 19) >= 0.5f) 1 else 0
                    val ch = (sub - 100) / 8
                    val bit = page * 8 + ((sub - 100) % 8)
                    val on = (doc.param(modId, ch).roundToInt() and (1 shl bit)) != 0
                    setStatus("GRID CH${ch + 1} S${bit + 1} ${if (on) "ON" else "OFF"}", nowMs, "GRID·8 CH${ch + 1} Step ${bit + 1}: ${if (on) "ON" else "OFF"} · Tap to toggle")
                } else {
                    val choices = buttonChoicesFor(m.kind, sub)
                    if (choices != null) {
                        val idx = doc.param(modId, choices.paramIdx).roundToInt() - choices.valueOffset
                        val cur = choices.options.getOrElse(idx) { "" }
                        setStatus("${m.label} $cur", nowMs, "${choices.title}: $cur · Hold A for list", "${choices.title}: $cur — Tap A to cycle or Hold A to pick")
                    } else {
                        val bm = ModuleGuides.buttonMeta(m.kind, sub)
                        setStatus("${m.label} ${bm.title.uppercase()}", nowMs, "${m.label} · ${bm.title}: ${bm.desc}")
                    }
                }
            }
            TargetId.KIND_JACK_IN, TargetId.KIND_JACK_OUT -> {
                val isOut = TargetId.kind(id) == TargetId.KIND_JACK_OUT
                val cable = doc.cables.lastOrNull {
                    if (isOut) it.fromModule == modId && it.fromPort == sub
                    else it.toModule == modId && it.toPort == sub
                }
                val peerSummary = if (cable != null) {
                    val peerMod = doc.moduleById(if (isOut) cable.toModule else cable.fromModule)
                    val peerPort = if (isOut) cable.toPort else cable.fromPort
                    val peerJack = if (peerMod != null) "${peerMod.label} ${ParamFormat.jackName(peerMod.kind, peerPort, !isOut)}" else "?"
                    val arrow = if (isOut) "→" else "←"
                    "$arrow $peerJack"
                } else null
                val (short, med, full) = ParamFormat.jackStatusTiers(m.label, m.kind, sub, isOut, peerSummary)
                // Live Voltage Probe readout (supports CV Expander jacks >= 64 too!)
                val peak = when {
                    isOut -> telemetry.outPeak(modId, sub)
                    sub >= CvExpanderRegistry.CV_PORT_BASE -> {
                        var sum = 0f
                        for (cb in doc.cables) {
                            if (cb.toModule == modId && cb.toPort == sub) {
                                sum += telemetry.outPeak(cb.fromModule, cb.fromPort)
                            }
                        }
                        sum
                    }
                    else -> telemetry.inPeak(modId, sub)
                }
                val vTenths = (peak * 10f).roundToInt() / 10f
                val vTag = when {
                    kotlin.math.abs(peak) < 0.05f -> "0.0V"
                    peak >= 4.5f -> "+${vTenths}V HI"
                    peak >= 0f -> "+${vTenths}V"
                    else -> "${vTenths}V"
                }
                setStatus("$short [$vTag]", nowMs, "$med [$vTag]", "$full [$vTag]")
            }
            TargetId.KIND_SEQ_STEP -> {
                when (m.kind) {
                    ModuleKind.SEQ_DUAL8 -> {
                        val pIdx = if (sub < 8) 5 + sub else 13 + (sub - 8)
                        val pStr = ParamFormat.formatParam(m.kind, pIdx, doc.param(modId, pIdx))
                        val swStr = ParamFormat.formatParam(m.kind, 21 + (sub % 8), doc.param(modId, 21 + (sub % 8)))
                        setStatus("${m.label} $pStr ($swStr)", nowMs, "$pStr · $swStr · B: Cycle Trig 1/2/Off")
                    }
                    ModuleKind.MOD_CURV8 -> {
                        val pIdx = 5 + sub.coerceIn(0, 7)
                        val pStr = ParamFormat.formatParam(m.kind, pIdx, doc.param(modId, pIdx))
                        setStatus("${m.label} $pStr", nowMs, "${m.label} Stage ${sub + 1}: $pStr · Drag or Hold A+Stick")
                    }
                    ModuleKind.OSC_HARM8 -> {
                        val pIdx = 4 + sub.coerceIn(0, 7)
                        val pStr = ParamFormat.formatParam(m.kind, pIdx, doc.param(modId, pIdx))
                        setStatus("${m.label} $pStr", nowMs, "${m.label} Harmonic ${sub + 1}: $pStr · Drag across drawbars")
                    }
                    else -> {
                        val pStr = ParamFormat.formatParam(m.kind, 2 + sub, doc.param(modId, 2 + sub))
                        val gOn = doc.param(modId, 10 + sub) >= 0.5f
                        val gStr = if (gOn) "ON" else "OFF"
                        setStatus("${m.label} $pStr ($gStr)", nowMs, "$pStr (GATE $gStr) · B: Toggle Gate", "$pStr (GATE $gStr) — Hold A+Stick: Pitch · B or ↓+A: Gate")
                    }
                }
            }
            TargetId.KIND_KEY -> setStatus("${m.label} KEY", nowMs)
        }
    }

    fun toJson(): String = json.encodeToString(doc.forStorage())

    /** Returns an ultra-compact compressed `PC1:...` share code for easy pasting on chat/web. */
    fun toShareCode(): String = PatchShareCodec.encode(doc)

    private fun parsePatchDocument(raw: String): PatchDocument? {
        if (PatchShareCodec.isShareCode(raw)) {
            return PatchShareCodec.decode(raw)
        }
        return try {
            json.decodeFromString<PatchDocument>(raw)
        } catch (_: Exception) {
            null
        }
    }

    /** Atomically persists the active rack as an autosave snapshot (called on pause / exit). */
    fun saveAutosaveNow(): Boolean = storage.saveAutosave(toJson())

    /** Restores the last autosaved session if present and valid; returns true if restored. */
    fun restoreAutosaveIfPresent(nowMs: Long): Boolean {
        val raw = storage.loadAutosave() ?: return false
        if (raw.isBlank()) return false
        val ok = loadJson(raw, nowMs)
        if (ok) setStatus("RESTORED: ${doc.name}", nowMs)
        return ok
    }

    fun loadJson(raw: String, nowMs: Long): Boolean {
        val parsed = parsePatchDocument(raw) ?: run {
            setStatus("CORRUPT PATCH FILE", nowMs, "Could not read patch code or JSON · kept current rack")
            return false
        }
        // Harden loaded document against older/partial patches (empty skiffs/rows, padded params, dangling refs)
        if (parsed.cases.isEmpty()) parsed.cases += RackCase(0, "SKIFF 1", mutableListOf(RackRow()))
        for (c in parsed.cases) if (c.rows.isEmpty()) c.rows += RackRow()
        val validIds = parsed.modules.map { it.id }.toHashSet()
        for (m in parsed.modules) {
            val defs = parsed.defaultParamsFor(m.kind)
            while (m.params.size < defs.size) m.params += defs[m.params.size]
        }
        parsed.cables.removeAll { it.fromModule !in validIds || it.toModule !in validIds }
        for (mk in parsed.macros) mk.bindings.removeAll { it.modId !in validIds }
        parsed.desk.ensureSize()
        if (parsed.scenes.any { it.key !in 0..7 || it.value.macros.size != 6 } ||
            parsed.modules.size > 128 || validIds.size != parsed.modules.size ||
            validIds.any { it !in 1..0xfdff }) return false
        parsed.nextModuleId = maxOf(parsed.nextModuleId, (validIds.maxOrNull() ?: 0) + 1)
        parsed.barBpm = parsed.barBpm.coerceIn(0, 300)
        parsed.fadeMs = parsed.fadeMs.coerceIn(0, 8000)
        doc = parsed.forStorage()
        resetViewportsAndSync()
        setStatus("LOADED ${doc.name}", nowMs)
        return true
    }

    companion object {
        val SEARCH_TAGS = listOf("", "CLOCK", "CHORD", "PITCH", "CHAOS", "LOGIC", "STEREO", "WEST", "MIX")
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    }
}
