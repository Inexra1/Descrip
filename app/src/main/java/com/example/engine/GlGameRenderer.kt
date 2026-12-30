package com.example.engine

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.BossType
import com.example.data.EnemyType
import com.example.simulation.RenderFrame
import com.example.simulation.SimulationEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class GlGameRenderer(
    private val engine: SimulationEngine,
    private val onRendererError: (String) -> Unit = {}
) : GLSurfaceView.Renderer {

    private var program = 0
    private var uMvp = 0
    private var uModel = 0
    private var uColor = 0
    private var uUseTex = 0
    private var uTexLoc = 0
    private var uNormalMat = 0
    private var uFogColor = 0
    private var uFogEnd = 0
    private var uCamPos = 0
    private var uEmissive = 0
    private var uLight0Pos = 0
    private var uLight0Col = 0
    private var uLight1Pos = 0
    private var uLight1Col = 0
    private var uLight2Pos = 0
    private var uLight2Col = 0
    private var aPos = 0
    private var aNorm = 0
    private var aUv = 0

    private var texWall = 0
    private var texFloor = 0
    private var texDoor = 0
    private var texCrate = 0

    private lateinit var cubeBuf: FloatBuffer
    private lateinit var planeBuf: FloatBuffer

    private val invModelScratch = FloatArray(16)
    private val normalScratch = FloatArray(16)
    private val normalMat3Scratch = FloatArray(9)

    // Lerped per-wing accent tint (see wingAccentForRoom), eases on room transitions
    private var accentR = 0.55f
    private var accentG = 0.65f
    private var accentB = 0.85f
    private var rendererErrorReported = false

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNs = System.nanoTime()
    private var aspect = 16f / 9f
    private var lastBoundBuf: FloatBuffer? = null

    private val vertexShaderCode = """
        uniform mat4 uMvp;
        uniform mat4 uModel;
        uniform mat3 uNormalMat;
        attribute vec3 aPos;
        attribute vec3 aNorm;
        attribute vec2 aUv;
        varying vec3 vWorldPos;
        varying vec3 vNorm;
        varying vec2 vUv;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vNorm = normalize(uNormalMat * aNorm);
            vUv = aUv;
            gl_Position = uMvp * vec4(aPos, 1.0);
        }
    """.trimIndent()

    // Dynamic 3-point lighting shader (ES 2.0 compatible for universal emulator/device support)
    private val fragmentShaderCode = """
        precision mediump float;
        uniform sampler2D uTex;
        uniform vec4 uColor;
        uniform float uUseTex;
        uniform float uEmissive;
        uniform vec3 uFogColor;
        uniform float uFogEnd;
        uniform vec3 uCamPos;
        uniform vec3 uLight0Pos;
        uniform vec3 uLight0Col;
        uniform vec3 uLight1Pos;
        uniform vec3 uLight1Col;
        uniform vec3 uLight2Pos;
        uniform vec3 uLight2Col;
        varying vec3 vWorldPos;
        varying vec3 vNorm;
        varying vec2 vUv;

        vec3 calcPoint(vec3 lp, vec3 lc, vec3 wp, vec3 n, float falloff) {
            vec3 toL = lp - wp;
            float d = length(toL);
            float att = 1.0 / (1.0 + d * d * falloff);
            float ndl = max(dot(n, toL / max(d, 0.001)), 0.0);
            return lc * (0.28 + 0.72 * ndl) * att;
        }

        void main() {
            vec4 baseCol = mix(uColor, texture2D(uTex, vUv) * uColor, uUseTex);
            vec3 n = normalize(vNorm);
            vec3 dirLight = normalize(vec3(0.32, 0.90, 0.24));
            float hemi = max(dot(n, dirLight), 0.0) * 0.34 + 0.30;
            vec3 dyn = calcPoint(uLight0Pos, uLight0Col, vWorldPos, n, 0.045)
                     + calcPoint(uLight1Pos, uLight1Col, vWorldPos, n, 0.025)
                     + calcPoint(uLight2Pos, uLight2Col, vWorldPos, n, 0.055);
            vec3 lit = baseCol.rgb * mix(vec3(hemi) + dyn, vec3(1.0), uEmissive);
            float dist = length(vWorldPos - uCamPos);
            float fog = clamp((dist - 5.0) / max(uFogEnd - 5.0, 1.0), 0.0, 1.0);
            vec3 finalCol = mix(lit, uFogColor, fog * 0.86);
            gl_FragColor = vec4(finalCol, baseCol.a);
        }
    """.trimIndent()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        rendererErrorReported = false
        GLES20.glClearColor(0.063f, 0.078f, 0.09f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = linkProgram(vertexShaderCode, fragmentShaderCode)
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uModel = GLES20.glGetUniformLocation(program, "uModel")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        uUseTex = GLES20.glGetUniformLocation(program, "uUseTex")
        uFogColor = GLES20.glGetUniformLocation(program, "uFogColor")
        uFogEnd = GLES20.glGetUniformLocation(program, "uFogEnd")
        uCamPos = GLES20.glGetUniformLocation(program, "uCamPos")
        uEmissive = GLES20.glGetUniformLocation(program, "uEmissive")
        uLight0Pos = GLES20.glGetUniformLocation(program, "uLight0Pos")
        uLight0Col = GLES20.glGetUniformLocation(program, "uLight0Col")
        uLight1Pos = GLES20.glGetUniformLocation(program, "uLight1Pos")
        uLight1Col = GLES20.glGetUniformLocation(program, "uLight1Col")
        uLight2Pos = GLES20.glGetUniformLocation(program, "uLight2Pos")
        uLight2Col = GLES20.glGetUniformLocation(program, "uLight2Col")
        uTexLoc = GLES20.glGetUniformLocation(program, "uTex")
        uNormalMat = GLES20.glGetUniformLocation(program, "uNormalMat")
        if (program != 0) {
            // Explicitly bind the texture sampler to unit 0 (never rely on the default)
            GLES20.glUseProgram(program)
            GLES20.glUniform1i(uTexLoc, 0)
            onRendererError("") // clear any stale fallback notice from a previous surface
        }
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aNorm = GLES20.glGetAttribLocation(program, "aNorm")
        aUv = GLES20.glGetAttribLocation(program, "aUv")

        texWall = ProceduralTextures.uploadTexture(ProceduralTextures.createConcreteWallBitmap())
        texFloor = ProceduralTextures.uploadTexture(ProceduralTextures.createFloorTileBitmap())
        texDoor = ProceduralTextures.uploadTexture(ProceduralTextures.createHazardDoorBitmap(), repeat = false)
        texCrate = ProceduralTextures.uploadTexture(ProceduralTextures.createCrateBitmap(), repeat = false)

        cubeBuf = createFloatBuffer(UNIT_CUBE_VERTS)
        planeBuf = createFloatBuffer(UNIT_PLANE_VERTS)
        lastBoundBuf = null
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspect = (width.toFloat() / height.coerceAtLeast(1)).coerceAtLeast(0.5f)
        engine.setViewportAspect(aspect)
    }

    override fun onDrawFrame(gl: GL10?) {
        // GLSurfaceView's continuous mode is display-vsynced; never stall the GL thread.
        // Menus and pause switch to WHEN_DIRTY in MainActivity.
        // Feed the raw display delta to the engine's fixed-step accumulator: gameplay
        // advances in identical 1/60s substeps on 30/60/120 Hz displays (the engine
        // clamps hitch deltas and caps substeps per frame to avoid a spiral of death).
        val now = System.nanoTime()
        val rawDt = (now - lastFrameNs) / 1_000_000_000f
        val dt = if (rawDt > 0.25f) SimulationEngine.FIXED_DT else rawDt
        lastFrameNs = now

        if (program == 0) return
        engine.step(dt)

        val f = engine.currentRenderFrame
        val strobe = 0.5f + 0.5f * sin(f.simTime * if (f.isHorde) 8.5f else 3.2f)
        val fogR = if (f.isHorde) 0.14f + strobe * 0.07f else if (f.isBoss) 0.12f + strobe * 0.04f else 0.063f
        val fogG = if (f.isHorde) 0.055f else if (f.isBoss) 0.065f else 0.078f
        val fogB = if (f.isHorde) 0.06f else if (f.isBoss) 0.075f else 0.09f

        GLES20.glClearColor(fogR, fogG, fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDepthMask(true)
        lastBoundBuf = null

        // Per-wing accent tint follows the player's current room (lerped for soft transitions)
        val roomAccent = wingAccentForRoom(engine.uiState.value.currentRoomName)
        val accentLerp = (dt * 2.5f).coerceIn(0f, 1f)
        accentR += (roomAccent.first - accentR) * accentLerp
        accentG += (roomAccent.second - accentG) * accentLerp
        accentB += (roomAccent.third - accentB) * accentLerp

        GLES20.glUseProgram(program)
        GLES20.glUniform1i(uTexLoc, 0)
        GLES20.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES20.glUniform1f(uFogEnd, f.fogEnd)
        GLES20.glUniform3f(uCamPos, f.camX, f.camY, f.camZ)

        // Upload 3 dynamic world lights:
        // Light 0: Player tactical headlamp + muzzle flash burst ahead of camera
        val fx = f.camX + sin(f.yaw) * 1.4f
        val fz = f.camZ - cos(f.yaw) * 1.4f
        val mf = f.muzzleFlash
        GLES20.glUniform3f(uLight0Pos, fx, f.camY, fz)
        GLES20.glUniform3f(uLight0Col, 0.72f + mf * 1.8f, 0.78f + mf * 1.2f, 0.74f + mf * 0.35f)

        // Light 1: Central facility emergency strobe light, wing-tinted outside alarm states
        val l1BaseR = if (f.isHorde) 1.55f * (0.5f + strobe * 0.5f) else if (f.isBoss) 1.25f else 0.65f
        val l1BaseG = if (f.isHorde) 0.18f else if (f.isBoss) 0.55f else 0.90f
        val l1BaseB = if (f.isHorde) 0.15f else if (f.isBoss) 0.18f else 0.72f
        val accentMix = if (f.isHorde || f.isBoss) 0.20f else 0.55f
        val l1r = l1BaseR * (1f - accentMix) + accentR * accentMix
        val l1g = l1BaseG * (1f - accentMix) + accentG * accentMix
        val l1b = l1BaseB * (1f - accentMix) + accentB * accentMix
        GLES20.glUniform3f(uLight1Pos, 0f, 3.8f, 0f)
        GLES20.glUniform3f(uLight1Col, l1r, l1g, l1b)

        // Light 2: Active Boss glow OR nearest uncompleted objective beacon OR toxic hazard glow
        val boss = f.boss
        val nextObj = f.objectives.firstOrNull { !it.completed }
        val firstHazard = f.hazards.firstOrNull { it.kind == 0 }
        when {
            boss != null -> {
                val hex = boss.type.accentHex
                val br = ((hex shr 16) and 0xFF) / 255f
                val bg = ((hex shr 8) and 0xFF) / 255f
                val bb = (hex and 0xFF) / 255f
                GLES20.glUniform3f(uLight2Pos, boss.x, 2.2f, boss.z)
                GLES20.glUniform3f(uLight2Col, br * 1.6f, bg * 1.6f, bb * 1.6f)
            }
            firstHazard != null -> {
                GLES20.glUniform3f(uLight2Pos, firstHazard.x, 1.0f, firstHazard.z)
                GLES20.glUniform3f(uLight2Col, 0.55f, 1.35f, 0.25f)
            }
            nextObj != null -> {
                GLES20.glUniform3f(uLight2Pos, nextObj.x, 2.3f, nextObj.z)
                GLES20.glUniform3f(uLight2Col, 1.15f, 0.72f, 0.20f)
            }
            else -> {
                GLES20.glUniform3f(uLight2Pos, 0f, 3.0f, -12f)
                GLES20.glUniform3f(uLight2Col, 0.35f, 0.8f, 0.55f)
            }
        }

        Matrix.perspectiveM(projMatrix, 0, f.fovDeg.coerceIn(28f, 108f), aspect, 0.1f, 80f)
        val cosP = cos(f.pitch)
        val lookX = f.camX + sin(f.yaw) * cosP
        val lookY = f.camY + sin(f.pitch)
        val lookZ = f.camZ - cos(f.yaw) * cosP
        Matrix.setLookAtM(viewMatrix, 0, f.camX, f.camY, f.camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Floor & ceiling
        drawPlane(0f, 0f, 0f, 52f, 44f, texFloor, 0.94f, 0.96f, 1f, 1f, 0f)
        drawBox(0f, 4.35f, 0f, 52f, 0.25f, 44f, 0, 0.12f, 0.14f, 0.17f, 1f, 0.08f)

        // Overhead structural steel rafters & pipe conduits
        for (rz in listOf(-14f, -7.5f, 0f, 7.5f, 14f)) {
            drawBox(0f, 4.02f, rz, 48f, 0.24f, 0.42f, 0, 0.20f, 0.23f, 0.26f, 1f, 0.05f)
        }
        // Overhead industrial pipe run
        drawBox(-9.2f, 3.72f, 0f, 0.22f, 0.22f, 34f, 0, 0.34f, 0.24f, 0.18f, 1f, 0.05f)
        drawBox(9.2f, 3.72f, 0f, 0.22f, 0.22f, 34f, 0, 0.24f, 0.32f, 0.35f, 1f, 0.05f)

        // Overhead emergency strip lights with protective housing cages (culled beyond fog)
        for (lx in listOf(-16f, 0f, 16f)) {
            for (lz in listOf(-14f, 0f, 14f)) {
                if (isBeyondFog(lx, lz, f)) continue
                val r = if (f.isHorde || f.isBoss) 0.98f else 0.74f
                val g = if (f.isHorde) 0.20f else if (f.isBoss) 0.54f else 0.88f
                val b = if (f.isHorde) 0.16f else if (f.isBoss) 0.16f else 0.80f
                val boost = 0.65f + strobe * 0.35f
                // Subtle per-wing identity: tint each strip toward its own wing's accent
                val stripAccent = wingAccentAt(lx, lz)
                val stripMix = if (f.isHorde || f.isBoss) 0.12f else 0.40f
                val sr = (r * (1f - stripMix) + stripAccent.first * stripMix) * boost
                val sg = (g * (1f - stripMix) + stripAccent.second * stripMix) * boost
                val sb = (b * (1f - stripMix) + stripAccent.third * stripMix) * boost
                drawBox(lx, 4.18f, lz, 3.4f, 0.12f, 0.48f, 0, 0.16f, 0.19f, 0.22f, 1f, 0.05f)
                drawBox(lx, 4.09f, lz, 3.0f, 0.07f, 0.24f, 0, sr, sg, sb, 1f, 1f)
            }
        }

        // Static walls, pillars (with steel cap & base trim), and crates
        for (w in f.staticWalls) {
            if (w.tag == "prop") continue // tanks/consoles: drawn by drawFacilityProps below
            val isCrate = w.tag == "crate"
            val tex = if (isCrate) texCrate else texWall
            val tint = if (w.tag == "pillar") 0.88f else 1f
            drawBox(w.centerX, w.height * 0.5f, w.centerZ, w.width, w.height, w.depth, tex, tint, tint, tint * 1.03f, 1f, 0f)
            if (w.tag == "pillar") {
                drawBox(w.centerX, 0.16f, w.centerZ, w.width + 0.16f, 0.32f, w.depth + 0.16f, 0, 0.22f, 0.25f, 0.28f, 1f, 0.05f)
                drawBox(w.centerX, w.height - 0.16f, w.centerZ, w.width + 0.16f, 0.32f, w.depth + 0.16f, 0, 0.22f, 0.25f, 0.28f, 1f, 0.05f)
                // Amber hazard collar strip mid-pillar
                drawBox(w.centerX, 1.35f, w.centerZ, w.width + 0.06f, 0.12f, w.depth + 0.06f, 0, 0.85f, 0.48f, 0.08f, 1f, 0.55f)
            }
        }

        // Detailed multi-part environmental props (bio-containment tanks & control consoles)
        drawFacilityProps(f)

        // Multi-part interactive blast doors with bulkhead frame & status beacons
        for (d in f.doors) {
            // Heavy frame pillars & header
            drawBox(d.box.minX - 0.18f, 2.0f, d.box.centerZ, 0.38f, 4.0f, d.box.depth + 0.32f, 0, 0.20f, 0.23f, 0.26f, 1f, 0.05f)
            drawBox(d.box.maxX + 0.18f, 2.0f, d.box.centerZ, 0.38f, 4.0f, d.box.depth + 0.32f, 0, 0.20f, 0.23f, 0.26f, 1f, 0.05f)
            drawBox(d.box.centerX, 3.92f, d.box.centerZ, d.box.width + 0.72f, 0.42f, d.box.depth + 0.34f, 0, 0.18f, 0.21f, 0.24f, 1f, 0.05f)
            // Twin sliding door leaf look: retract neatly inside the ceiling header when open instead of poking into void
            val halfW = d.box.width * 0.49f
            if (!d.isOpen) {
                drawBox(d.box.centerX - halfW * 0.5f, d.box.height * 0.5f, d.box.centerZ, halfW, d.box.height, d.box.depth, texDoor, 1f, 1f, 1f, 1f, 0.12f)
                drawBox(d.box.centerX + halfW * 0.5f, d.box.height * 0.5f, d.box.centerZ, halfW, d.box.height, d.box.depth, texDoor, 0.94f, 0.94f, 0.98f, 1f, 0.12f)
            } else {
                drawBox(d.box.centerX - halfW * 0.5f, 3.68f, d.box.centerZ, halfW, 0.24f, d.box.depth, texDoor, 0.7f, 0.76f, 0.78f, 1f, 0.10f)
                drawBox(d.box.centerX + halfW * 0.5f, 3.68f, d.box.centerZ, halfW, 0.24f, d.box.depth, texDoor, 0.66f, 0.72f, 0.74f, 1f, 0.10f)
            }
            // Lock beacon
            val beaconR = if (d.isOpen) 0.25f else 0.95f
            val beaconG = if (d.isOpen) 0.92f else 0.20f
            drawBox(d.box.centerX, 3.92f, d.box.centerZ, 1.15f, 0.20f, d.box.depth + 0.44f, 0, beaconR, beaconG, 0.2f, 1f, 1f)
        }

        // Reinforced barricades with steel crossbeams
        for (b in f.barricades) {
            val h = (b.box.height * b.hpFraction.coerceAtLeast(0.28f))
            drawBox(b.box.centerX, h * 0.5f, b.box.centerZ, b.box.width, h, b.box.depth, texCrate, 0.95f, 0.65f, 0.25f, 1f, 0.08f)
            drawBox(b.box.centerX, h + 0.05f, b.box.centerZ, b.box.width + 0.08f, 0.12f, b.box.depth + 0.16f, 0, 0.85f, 0.48f, 0.1f, 1f, 0.4f)
        }

        // Multi-part environmental objective relay stations
        for (o in f.objectives) {
            val r = if (o.completed) 0.25f else 0.95f
            val g = if (o.completed) 0.92f else 0.62f
            val b = if (o.completed) 0.45f else 0.14f
            // Pedestal base & twin capacitor spires
            drawBox(o.x, 0.22f, o.z, 1.45f, 0.44f, 1.45f, 0, 0.20f, 0.24f, 0.28f, 1f, 0.05f)
            drawBox(o.x, 0.95f, o.z, 0.85f, 1.25f, 0.85f, 0, 0.16f, 0.20f, 0.24f, 1f, 0.05f)
            drawBox(o.x - 0.56f, 1.25f, o.z, 0.18f, 1.85f, 0.18f, 0, 0.28f, 0.32f, 0.36f, 1f, 0.12f)
            drawBox(o.x + 0.56f, 1.25f, o.z, 0.18f, 1.85f, 0.18f, 0, 0.28f, 0.32f, 0.36f, 1f, 0.12f)
            // Rotating glowing relay core
            val bob = sin(f.simTime * 3.2f) * 0.12f
            drawRotatedBox(o.x, 2.28f + bob, o.z, 0.46f, 0.46f, 0.46f, f.simTime * 1.4f, r, g, b, 1f, 0.92f)
            // Vertical locator beacon shaft (translucent pass without depth write)
            GLES20.glDepthMask(false)
            drawBox(o.x, 3.2f, o.z, 0.09f, 1.9f, 0.09f, 0, r, g, b, 0.26f, 1f)
            GLES20.glDepthMask(true)
        }

        // Resupply crates with readiness strip
        for ((rx, rz, ready) in f.resupplyPositions) {
            drawBox(rx, 0.50f, rz, 1.15f, 1.0f, 0.85f, texCrate, if (ready) 0.85f else 0.45f, if (ready) 1.0f else 0.45f, 0.72f, 1f, if (ready) 0.15f else 0f)
            drawBox(rx, 1.06f, rz, 0.92f, 0.10f, 0.62f, 0, if (ready) 0.3f else 0.4f, if (ready) 0.95f else 0.3f, if (ready) 0.65f else 0.3f, 1f, if (ready) 0.95f else 0.15f)
        }

        // Shootable cryo-plasma barrels (armored steel caps + glowing cyan plasma core + amber stripe)
        for (b in f.barrels) {
            val pulse = 0.78f + 0.22f * sin(f.simTime * 5.2f + b.x * 1.3f)
            val flash = b.hitFlash.coerceIn(0f, 1f)
            val lowHp = b.hpFraction < 0.5f
            val baseR = 0.16f + flash * 0.7f
            val baseG = 0.20f + flash * 0.7f
            val baseB = 0.26f + flash * 0.7f
            val coreR = if (lowHp) 1.0f else (0.12f + flash * 0.85f)
            val coreG = if (lowHp) (0.48f + 0.4f * pulse) else (0.86f * pulse + flash * 0.14f)
            val coreB = if (lowHp) 0.18f else 1.0f
            // Heavy steel base & upper rim
            drawBox(b.x, 0.11f, b.z, 0.76f, 0.22f, 0.76f, 0, baseR, baseG, baseB, 1f, 0.10f)
            drawBox(b.x, 1.06f, b.z, 0.76f, 0.18f, 0.76f, 0, baseR, baseG, baseB, 1f, 0.12f)
            // Glowing pressurized cryo-plasma chamber
            drawBox(b.x, 0.58f, b.z, 0.66f, 0.72f, 0.66f, 0, coreR, coreG, coreB, 0.94f, 0.95f)
            // Amber hazard collar
            drawBox(b.x, 0.58f, b.z, 0.78f, 0.11f, 0.78f, 0, 0.98f, 0.66f, 0.12f, 1f, 0.42f)
            // Subtle floor ring telegraph around volatile barrel
            GLES20.glDepthMask(false)
            drawFloorRing(b.x, b.z, 0.95f, 0.08f, coreR, coreG, coreB, 0.34f * pulse, 12)
            GLES20.glDepthMask(true)
        }

        // Hazards with crisp octagonal floor warning rings (no depth write for translucency)
        GLES20.glDepthMask(false)
        for (h in f.hazards) {
            when (h.kind) {
                0 -> {
                    val pulse = 0.85f + 0.15f * sin(f.simTime * 6f)
                    drawBox(h.x, 0.03f, h.z, h.radius * 1.45f, 0.04f, h.radius * 1.45f, 0, 0.44f * pulse, 0.88f * pulse, 0.18f, 0.42f * h.lifeFraction + 0.16f, 0.95f)
                    drawFloorRing(h.x, h.z, h.radius, 0.12f, 0.58f, 0.96f, 0.25f, 0.72f * h.lifeFraction + 0.2f, 16)
                }
                1 -> {
                    val r = h.radius * (1f - h.lifeFraction * 0.65f)
                    drawFloorRing(h.x, h.z, r, 0.34f, 0.98f, 0.52f, 0.10f, h.lifeFraction * 0.92f, 20)
                }
                2 -> {
                    val r = h.radius * (1f - h.lifeFraction * 0.7f)
                    drawFloorRing(h.x, h.z, r, 0.28f, 0.90f, 0.66f, 0.98f, h.lifeFraction * 0.78f, 20, y = 0.85f)
                }
                3 -> {
                    val pulse = 0.6f + 0.4f * sin(f.simTime * 14f)
                    drawBox(h.x, 0.05f, h.z, h.radius * 1.1f, 0.07f, h.radius * 1.1f, 0, 0.20f, 0.75f * pulse, 1.0f, 0.42f, 0.95f)
                    drawFloorRing(h.x, h.z, h.radius * 0.95f, 0.10f, 0.35f, 0.88f, 1.0f, 0.78f * pulse, 12)
                }
                4 -> {
                    // Expanding cyan-white cryo-plasma shockwave blast ring (non-graphic)
                    val expand = 1f - h.lifeFraction
                    val r = (h.radius * (0.22f + expand * 0.92f)).coerceAtLeast(0.4f)
                    drawFloorRing(h.x, h.z, r, 0.42f, 0.22f, 0.94f, 1.0f, h.lifeFraction * 0.96f, 24, y = 0.35f)
                    drawFloorRing(h.x, h.z, r * 0.72f, 0.24f, 0.88f, 0.98f, 1.0f, h.lifeFraction * 0.85f, 20, y = 0.75f)
                    drawBox(h.x, 0.04f, h.z, r * 1.15f, 0.05f, r * 1.15f, 0, 0.20f, 0.86f, 1.0f, h.lifeFraction * 0.34f, 1.0f)
                }
            }
        }
        GLES20.glDepthMask(true)

        // Defenses (multi-part turret, drone, ammo station)
        for (d in f.defenses) {
            when (d.kind) {
                0 -> {
                    drawBox(d.x, 0.12f, d.z, 0.85f, 0.24f, 0.85f, 0, 0.20f, 0.23f, 0.26f, 1f, 0.05f)
                    drawBox(d.x, 0.62f, d.z, 0.36f, 0.88f, 0.36f, 0, 0.26f, 0.30f, 0.34f, 1f, 0.08f)
                    val frac = d.ammoFraction.coerceIn(0f, 1f)
                    val active = frac > 0.01f
                    drawRotatedBox(
                        d.x, 1.18f, d.z, 0.46f, 0.30f, 0.92f, d.yaw,
                        if (active) 0.60f else 0.42f,
                        if (active) 0.84f else 0.36f,
                        if (active) 0.66f else 0.36f,
                        if (active) 0.35f else 0.12f
                    )
                    // Ammo status light strip on turret housing
                    val ar = if (frac <= 0.01f) 0.95f else if (frac < 0.35f) 0.98f else 0.25f
                    val ag = if (frac <= 0.01f) 0.20f else if (frac < 0.35f) 0.68f else 0.95f
                    val ab = if (frac <= 0.01f) 0.18f else if (frac < 0.35f) 0.16f else 0.72f
                    drawBox(d.x, 1.38f, d.z, 0.42f * frac.coerceAtLeast(0.16f), 0.06f, 0.18f, 0, ar, ag, ab, 1f, 0.95f)
                }
                1 -> {
                    val y = 2.05f + sin(d.bob) * 0.15f
                    drawRotatedBox(d.x, y, d.z, 0.58f, 0.20f, 0.58f, d.bob * 0.6f, 0.42f, 0.86f, 0.96f, 0.72f)
                    drawRotatedBox(d.x, y + 0.12f, d.z, 0.88f, 0.04f, 0.10f, d.bob * 3.5f, 0.82f, 0.95f, 1.0f, 0.9f)
                }
                2 -> {
                    drawBox(d.x, 0.45f, d.z, 0.88f, 0.9f, 0.68f, texCrate, 0.76f, 0.94f, 0.76f, 1f, 0.22f)
                }
            }
        }

        // Thrown Cryo-EMP grenades
        for (g in f.grenades) {
            val pulse = 0.6f + 0.4f * sin(f.simTime * 22f)
            drawOrientedBox(g.x, g.y, g.z, 0.20f, 0.20f, 0.20f, g.spin, g.spin * 57f, 0.26f, 0.92f * pulse, 1.0f, 0.95f)
            GLES20.glDepthMask(false)
            drawFloorRing(g.x, g.z, 0.42f + (1f - g.lifeFraction) * 0.35f, 0.07f, 0.28f, 0.92f, 1.0f, 0.48f * pulse, 10, y = 0.05f)
            GLES20.glDepthMask(true)
        }

        // Loot pickups
        for (l in f.loot) {
            val y = 0.44f + sin(l.bob) * 0.12f
            val (r, g, b) = when (l.kind) {
                0 -> Triple(1.0f, 0.72f, 0.25f)
                1 -> Triple(0.48f, 0.85f, 0.98f)
                3 -> Triple(1.0f, 0.92f, 0.28f)
                else -> Triple(0.42f, 0.94f, 0.56f)
            }
            val sz = if (l.kind == 3) 0.48f else 0.38f
            val em = if (l.kind == 3) 1.0f else 0.95f
            drawRotatedBox(l.x, y, l.z, sz, sz, sz, l.bob * (if (l.kind == 3) 1.8f else 0.8f), r, g, b, em)
            if (l.kind == 3) {
                GLES20.glDepthMask(false)
                drawFloorRing(l.x, l.z, 0.65f, 0.08f, 0.25f, 0.95f, 1.0f, 0.65f, 12, y = 0.06f)
                GLES20.glDepthMask(true)
            }
        }

        // Enemies (articulated multi-part silhouettes)
        for (e in f.enemies) {
            drawEnemy(e.x, e.z, e.yaw, e.type, e.hitFlash, e.animPhase, e.stunned)
        }

        // Active Boss
        f.boss?.let { b ->
            drawBoss(
                b.x, b.z, b.yaw, b.type, b.hitFlash, b.animPhase,
                b.telegraphing, b.telegraphProgress, b.pendingAbility,
                b.telegraphTargetX, b.telegraphTargetZ,
                b.charging, b.chargeDirX, b.chargeDirZ, f.simTime
            )
        }

        // Translucent FX pass (tracers, impact sparks, atmospheric dust) without depth writes
        GLES20.glDepthMask(false)
        // Enhanced 3D pitch-accurate energy tracers with glowing inner core (non-graphic!)
        for (t in f.tracers) {
            val mx = (t.x1 + t.x2) * 0.5f
            val my = (t.y1 + t.y2) * 0.5f
            val mz = (t.z1 + t.z2) * 0.5f
            val dx = t.x2 - t.x1
            val dy = t.y2 - t.y1
            val dz = t.z2 - t.z1
            val horiz = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
            val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
            val yawT = kotlin.math.atan2(dx, dz)
            val pitchDeg = -Math.toDegrees(kotlin.math.atan2(dy.toDouble(), horiz.toDouble())).toFloat()
            // Outer glow sheath
            drawOrientedBox(mx, my, mz, t.width, t.width, len, yawT, pitchDeg, t.colorR, t.colorG, t.colorB, 1f, t.alpha * 0.75f)
            // Bright hot core
            drawOrientedBox(mx, my, mz, t.width * 0.42f, t.width * 0.42f, len, yawT, pitchDeg, 1f, 0.98f, 0.92f, 1f, t.alpha)
        }

        // Non-graphic impact sparks / dissolve cubes
        for (p in f.particles) {
            drawBox(p.x, p.y, p.z, p.size, p.size, p.size, 0, p.r, p.g, p.b, p.alpha, 1f)
        }

        // Drifting atmospheric dust motes suspended in Sector-04 air (strictly driven by simTime)
        drawDustMotes(f)
        GLES20.glDepthMask(true)

        // Multi-part first-person weapon viewmodel for all 6 weapons
        // Reset fog, camera, and lighting uniforms to view space so the gun stays crisp in every room
        GLES20.glUniform3f(uCamPos, 0f, 0f, 0f)
        GLES20.glUniform1f(uFogEnd, 500f)
        GLES20.glUniform3f(uLight0Pos, 0.55f, 0.85f, 0.65f)
        GLES20.glUniform3f(uLight0Col, 0.68f, 0.72f, 0.78f)
        val vmFlash = f.muzzleFlash
        GLES20.glUniform3f(uLight1Pos, 0.12f, -0.05f, -0.95f)
        if (vmFlash > 0.05f) {
            val isArc = f.activeWeaponId == "xr9"
            GLES20.glUniform3f(uLight1Col, (if (isArc) 0.35f else 1.25f) * vmFlash, (if (isArc) 1.05f else 0.88f) * vmFlash, (if (isArc) 1.25f else 0.45f) * vmFlash)
        } else {
            GLES20.glUniform3f(uLight1Col, 0f, 0f, 0f)
        }
        GLES20.glUniform3f(uLight2Pos, -0.6f, 0.2f, 0.4f)
        GLES20.glUniform3f(uLight2Col, 0.20f, 0.26f, 0.32f)
        WeaponViewmodels.draw(f, projMatrix, viewMatrix, vpMatrix, modelMatrix, mvpMatrix) { t, r, g, b, a, em ->
            drawRawCube(t, r, g, b, a, em)
        }
    }

    private fun drawFacilityProps(f: RenderFrame) {
        val simTime = f.simTime
        val bioPulse = 0.78f + 0.22f * sin(simTime * 2.2f)
        // Bio-research containment tanks (Containment Lab & Atrium corners)
        val tanks = listOf(
            -7.6f to -16.8f,
            7.6f to -16.8f,
            -8.2f to -6.2f,
            8.2f to 6.2f,
            13.2f to -6.0f
        )
        for ((tx, tz) in tanks) {
            if (isBeyondFog(tx, tz, f)) continue
            drawBox(tx, 0.35f, tz, 1.3f, 0.7f, 1.3f, 0, 0.18f, 0.22f, 0.26f, 1f, 0.05f)
            drawBox(tx, 3.3f, tz, 1.3f, 0.5f, 1.3f, 0, 0.18f, 0.22f, 0.26f, 1f, 0.05f)
            // Specimen silhouette inside tank (drawn opaque before translucent fluid)
            val floatY = 1.9f + sin(simTime * 1.4f + tx) * 0.12f
            drawBox(tx, floatY, tz, 0.34f, 0.95f, 0.28f, 0, 0.14f, 0.24f, 0.18f, 1f, 0.25f)
            // Steel strut ribs
            drawBox(tx - 0.52f, 1.9f, tz - 0.52f, 0.1f, 2.5f, 0.1f, 0, 0.28f, 0.32f, 0.36f, 1f, 0.05f)
            drawBox(tx + 0.52f, 1.9f, tz + 0.52f, 0.1f, 2.5f, 0.1f, 0, 0.28f, 0.32f, 0.36f, 1f, 0.05f)
            // Translucent glowing bio-fluid core without depth write so specimen stays visible
            GLES20.glDepthMask(false)
            drawBox(tx, 1.9f, tz, 0.88f, 2.4f, 0.88f, 0, 0.32f * bioPulse, 0.82f * bioPulse, 0.38f * bioPulse, 0.42f, 0.85f)
            GLES20.glDepthMask(true)
        }

        // Wall-mounted research consoles with glowing terminal screens
        val consoles = listOf(
            Triple(-14.2f, -6.9f, 0f),
            Triple(14.2f, 6.9f, 3.14f),
            Triple(-18.8f, 18.7f, 3.14f)
        )
        for ((cx, cz, cYaw) in consoles) {
            if (isBeyondFog(cx, cz, f)) continue
            drawRotatedBox(cx, 0.65f, cz, 1.6f, 1.3f, 0.65f, cYaw, 0.18f, 0.21f, 0.25f, 0.05f)
            drawRotatedBox(cx, 1.25f, cz, 1.25f, 0.52f, 0.12f, cYaw, 0.92f, 0.58f, 0.18f, 0.92f)
        }
    }

    private fun drawEnemy(x: Float, z: Float, yaw: Float, type: EnemyType, hitFlash: Float, phase: Float, stunned: Boolean) {
        val hex = type.colorHex
        var r = ((hex shr 16) and 0xFF) / 255f
        var g = ((hex shr 8) and 0xFF) / 255f
        var b = (hex and 0xFF) / 255f
        if (hitFlash > 0f) {
            r += (1f - r) * hitFlash
            g += (1f - g) * hitFlash
            b += (1f - b) * hitFlash
        } else if (stunned) {
            b = 0.95f
        }
        val bob = sin(phase) * if (type == EnemyType.RUNNER) 0.12f else 0.06f
        val swing = sin(phase) * 0.22f
        val torsoW = type.radius * 1.45f
        val torsoH = type.height * 0.48f
        val headY = type.height * 0.85f + bob
        // Articulated legs (stride along enemy facing vector)
        val strideX = sin(yaw) * (swing * 0.3f)
        val strideZ = cos(yaw) * (swing * 0.3f)
        drawRotatedBox(x - cos(yaw) * 0.16f + strideX, 0.36f, z + sin(yaw) * 0.16f + strideZ, torsoW * 0.30f, 0.72f, torsoW * 0.36f, yaw, r * 0.6f, g * 0.6f, b * 0.6f, 0.05f)
        drawRotatedBox(x + cos(yaw) * 0.16f - strideX, 0.36f, z - sin(yaw) * 0.16f - strideZ, torsoW * 0.30f, 0.72f, torsoW * 0.36f, yaw, r * 0.6f, g * 0.6f, b * 0.6f, 0.05f)
        // Torso & shoulders
        drawRotatedBox(x, 0.72f + torsoH * 0.5f + bob, z, torsoW, torsoH, torsoW * 0.6f, yaw, r, g, b, hitFlash * 0.8f)
        drawRotatedBox(x, 0.72f + torsoH * 0.82f + bob, z, torsoW * 1.24f, torsoH * 0.26f, torsoW * 0.66f, yaw, r * 0.82f, g * 0.82f, b * 0.82f, hitFlash * 0.6f)
        // Outstretched arms
        val fwdX = sin(yaw) * 0.24f
        val fwdZ = cos(yaw) * 0.24f
        drawRotatedBox(x + cos(yaw) * (torsoW * 0.62f) + fwdX, 1.15f + bob, z - sin(yaw) * (torsoW * 0.62f) + fwdZ, 0.16f, 0.18f, 0.48f, yaw, r * 0.9f, g * 0.9f, b * 0.9f, hitFlash * 0.6f)
        drawRotatedBox(x - cos(yaw) * (torsoW * 0.62f) + fwdX, 1.15f + bob, z + sin(yaw) * (torsoW * 0.62f) + fwdZ, 0.16f, 0.18f, 0.48f, yaw, r * 0.9f, g * 0.9f, b * 0.9f, hitFlash * 0.6f)
        // Head + glowing visor/eyes
        drawRotatedBox(x, headY, z, 0.36f, 0.36f, 0.36f, yaw, r * 1.1f, g * 1.1f, b * 1.1f, 0.1f + hitFlash * 0.8f)
        val eyeR = if (type == EnemyType.MUTANT) 0.58f else 1.0f
        val eyeG = if (type == EnemyType.MUTANT) 0.98f else 0.28f
        val eyeB = if (type == EnemyType.MUTANT) 0.22f else 0.18f
        drawRotatedBox(x + sin(yaw) * 0.19f, headY + 0.03f, z + cos(yaw) * 0.19f, 0.24f, 0.09f, 0.08f, yaw, eyeR, eyeG, eyeB, 1f)
    }

    private fun drawBoss(
        x: Float, z: Float, yaw: Float, type: BossType,
        hitFlash: Float, phase: Float, telegraphing: Boolean,
        telegraphProgress: Float, pendingAbility: Int,
        telegraphTargetX: Float, telegraphTargetZ: Float,
        charging: Boolean, chargeDx: Float, chargeDz: Float,
        simTime: Float
    ) {
        val hex = type.accentHex
        val ar = ((hex shr 16) and 0xFF) / 255f
        val ag = ((hex shr 8) and 0xFF) / 255f
        val ab = (hex and 0xFF) / 255f
        val baseTint = if (hitFlash > 0f) 0.95f else 0.24f
        val em = if (telegraphing || charging) 0.92f else hitFlash * 0.85f
        val bob = sin(phase) * 0.11f

        // Always render a subtle boss presence ring on the floor (no depth write)
        GLES20.glDepthMask(false)
        drawFloorRing(x, z, type.radius * 1.45f, 0.08f, ar, ag, ab, 0.42f, 16)

        // 3D Floor telegraph warning geometry matching the incoming signature ability
        if (telegraphing) {
            val pulse = 0.65f + 0.35f * sin(simTime * 18f)
            when (pendingAbility) {
                0 -> { // Seismic Slam: outer 5.2m warning ring + expanding fill ring
                    drawFloorRing(x, z, 5.2f, 0.18f, 0.98f, 0.52f, 0.08f, 0.90f * pulse, 24)
                    drawFloorRing(x, z, (0.9f + telegraphProgress * 4.3f), 0.26f, 1.0f, 0.72f, 0.18f, 0.72f, 20)
                }
                1 -> { // Sonic Pulse: expanding acoustic wave rings up to 7.2m
                    drawFloorRing(x, z, 7.2f, 0.16f, 0.88f, 0.62f, 0.96f, 0.82f * pulse, 24)
                    drawFloorRing(x, z, (1.0f + telegraphProgress * 6.2f), 0.22f, 0.96f, 0.82f, 1.0f, 0.68f, 20, y = 0.12f)
                }
                2 -> { // Charger Bull Rush: bright red charge corridor + side guard rails
                    val lYaw = kotlin.math.atan2(chargeDx, chargeDz)
                    val laneLen = 10.5f
                    drawRotatedBox(x + chargeDx * (laneLen * 0.5f), 0.05f, z + chargeDz * (laneLen * 0.5f), 2.1f, 0.04f, laneLen, lYaw, 0.98f, 0.15f, 0.12f, 1f, 0.34f * pulse)
                    val sideX = -chargeDz * 1.08f
                    val sideZ = chargeDx * 1.08f
                    drawRotatedBox(x + sideX + chargeDx * (laneLen * 0.5f), 0.07f, z + sideZ + chargeDz * (laneLen * 0.5f), 0.14f, 0.06f, laneLen, lYaw, 1.0f, 0.32f, 0.24f, 1f, 0.92f)
                    drawRotatedBox(x - sideX + chargeDx * (laneLen * 0.5f), 0.07f, z - sideZ + chargeDz * (laneLen * 0.5f), 0.14f, 0.06f, laneLen, lYaw, 1.0f, 0.32f, 0.24f, 1f, 0.92f)
                }
                3 -> { // Toxic Vent: draw at actual predicted drop coordinates matching 2.8m pool radius
                    drawFloorRing(telegraphTargetX, telegraphTargetZ, 2.8f, 0.20f, 0.56f, 0.96f, 0.22f, 0.88f * pulse, 20)
                    drawFloorRing(telegraphTargetX, telegraphTargetZ, (0.6f + telegraphProgress * 2.2f), 0.22f, 0.72f, 1.0f, 0.38f, 0.65f, 16)
                }
            }
        } else if (charging && (type == BossType.THE_CHARGER || type == BossType.THE_OVERLORD)) {
            val lYaw = kotlin.math.atan2(chargeDx, chargeDz)
            drawRotatedBox(x + chargeDx * 4.5f, 0.07f, z + chargeDz * 4.5f, 2.0f, 0.05f, 9f, lYaw, 1.0f, 0.18f, 0.14f, 1f, 0.55f)
        }
        GLES20.glDepthMask(true)

        val w = type.radius * 1.52f
        val h = type.height
        drawRotatedBox(x, h * 0.24f, z, w * 0.84f, h * 0.48f, w * 0.62f, yaw, baseTint, baseTint, baseTint + 0.04f, em * 0.3f)
        drawRotatedBox(x, h * 0.62f + bob, z, w, h * 0.42f, w * 0.72f, yaw, baseTint + ar * 0.35f, baseTint + ag * 0.25f, baseTint + ab * 0.2f, em)
        drawRotatedBox(x, h * 0.78f + bob, z, w * 1.38f, 0.50f, w * 0.68f, yaw, 0.2f + ar * 0.45f, 0.2f + ag * 0.35f, 0.2f + ab * 0.25f, 0.25f + em * 0.6f)
        drawRotatedBox(x, h * 0.66f + bob, z, 0.52f, 0.52f, w * 0.86f, yaw, ar, ag, ab, 1f)
        drawRotatedBox(x, h * 0.95f + bob, z, 0.60f, 0.46f, 0.60f, yaw, ar, ag, ab, 0.88f)
    }

    private fun drawFloorRing(
        cx: Float, cz: Float, radius: Float, thickness: Float,
        r: Float, g: Float, b: Float, alpha: Float,
        segments: Int, y: Float = 0.06f
    ) {
        if (radius <= 0.1f || alpha <= 0.02f) return
        val step = (2.0 * Math.PI / segments).toFloat()
        val segLen = 2f * radius * kotlin.math.sin(step * 0.5f) + 0.06f
        for (i in 0 until segments) {
            val ang = i * step
            val sx = cx + sin(ang) * radius
            val sz = cz + cos(ang) * radius
            drawRotatedBox(sx, y, sz, segLen, 0.05f, thickness, ang, r, g, b, 1f, alpha)
        }
    }

    private fun drawDustMotes(f: RenderFrame) {
        val t = f.simTime
        val mr = if (f.isHorde) 1.0f else if (f.isBoss) 0.98f else 0.72f
        val mg = if (f.isHorde) 0.58f else if (f.isBoss) 0.76f else 0.88f
        val mb = if (f.isHorde) 0.52f else if (f.isBoss) 0.44f else 0.78f
        val span = 18f
        val count = 26
        for (i in 0 until count) {
            val seed = i * 1.618034f
            val worldX = seed * 7.3f + sin(t * 0.35f + seed * 3.1f) * 0.85f
            val worldZ = seed * 11.7f + cos(t * 0.28f + seed * 2.4f) * 0.85f
            val relX = (((worldX - f.camX) % span) + span) % span - span * 0.5f
            val relZ = (((worldZ - f.camZ) % span) + span) % span - span * 0.5f
            val mx = f.camX + relX
            val mz = f.camZ + relZ
            if (isBeyondFog(mx, mz, f)) continue
            val my = 0.6f + ((seed * 3.7f + t * 0.14f) % 3.1f)
            val twinkle = 0.18f + 0.18f * sin(t * 1.8f + seed * 5.2f)
            val sz = 0.028f + (i % 3) * 0.012f
            drawBox(mx, my, mz, sz, sz, sz, 0, mr, mg, mb, twinkle, 1f)
        }
    }

    private fun drawPlane(
        x: Float, y: Float, z: Float,
        sx: Float, sz: Float,
        texId: Int, r: Float, g: Float, b: Float, a: Float, emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, 1f, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        uploadNormalMatrix()
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform1f(uEmissive, emissive)
        if (texId != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1f(uUseTex, 1f)
        } else {
            GLES20.glUniform1f(uUseTex, 0f)
        }
        bindVertexBuffer(planeBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        texId: Int, r: Float, g: Float, b: Float, a: Float, emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawRawCube(texId, r, g, b, a, emissive)
    }

    private fun drawRotatedBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawRad: Float,
        r: Float, g: Float, b: Float, emissive: Float, a: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawRawCube(0, r, g, b, a, emissive)
    }

    private fun drawOrientedBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawRad: Float, pitchDeg: Float,
        r: Float, g: Float, b: Float, emissive: Float, a: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawRawCube(0, r, g, b, a, emissive)
    }

    private fun drawRawCube(texId: Int, r: Float, g: Float, b: Float, a: Float, emissive: Float) {
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        uploadNormalMatrix()
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform1f(uEmissive, emissive)
        if (texId != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1f(uUseTex, 1f)
        } else {
            GLES20.glUniform1f(uUseTex, 0f)
        }
        bindVertexBuffer(cubeBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun bindVertexBuffer(buf: FloatBuffer) {
        if (buf === lastBoundBuf) return
        lastBoundBuf = buf
        val stride = 8 * 4
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(aNorm)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(6)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, stride, buf)
    }

    /**
     * Uploads the inverse-transpose of the model upper 3x3 as the normal matrix.
     * Correct under non-uniform scale (plain mat3(uModel) skews lighting on stretched boxes).
     */
    private fun uploadNormalMatrix() {
        if (uNormalMat == 0) return
        if (Matrix.invertM(invModelScratch, 0, modelMatrix, 0)) {
            Matrix.transposeM(normalScratch, 0, invModelScratch, 0)
        } else {
            Matrix.setIdentityM(normalScratch, 0)
        }
        // Pack the mat3 (column-major) out of the transposed mat4 scratch
        normalMat3Scratch[0] = normalScratch[0]
        normalMat3Scratch[1] = normalScratch[1]
        normalMat3Scratch[2] = normalScratch[2]
        normalMat3Scratch[3] = normalScratch[4]
        normalMat3Scratch[4] = normalScratch[5]
        normalMat3Scratch[5] = normalScratch[6]
        normalMat3Scratch[6] = normalScratch[8]
        normalMat3Scratch[7] = normalScratch[9]
        normalMat3Scratch[8] = normalScratch[10]
        GLES20.glUniformMatrix3fv(uNormalMat, 1, false, normalMat3Scratch, 0)
    }

    /** True when (x, z) lies beyond the fogged-out range and drawing it would be wasted work. */
    private fun isBeyondFog(x: Float, z: Float, f: RenderFrame): Boolean {
        val dx = x - f.camX
        val dz = z - f.camZ
        val limit = f.fogEnd + 2f
        return dx * dx + dz * dz > limit * limit
    }

    /** Subtle per-wing accent RGB keyed by FacilityMap room name (no extra textures/memory). */
    private fun wingAccentForRoom(roomName: String): Triple<Float, Float, Float> = when (roomName) {
        "MAIN ATRIUM" -> Triple(0.55f, 0.65f, 0.85f)       // cool slate
        "ARMORY BAY" -> Triple(0.45f, 0.65f, 1.05f)        // steel-blue
        "MEDICAL CORRIDOR" -> Triple(0.45f, 1.00f, 1.05f)  // sterile cyan
        "CONTAINMENT LAB" -> Triple(0.55f, 1.05f, 0.55f)   // bio-green
        "REACTOR WING" -> Triple(1.10f, 0.75f, 0.35f)      // warm amber
        "EXTRACTION AIRLOCK" -> Triple(1.05f, 0.45f, 0.40f) // hazard red
        else -> Triple(0.55f, 0.65f, 0.85f)
    }

    private fun wingAccentAt(x: Float, z: Float): Triple<Float, Float, Float> = when {
        z >= 8f && x < 0f -> wingAccentForRoom("REACTOR WING")
        z >= 8f -> wingAccentForRoom("EXTRACTION AIRLOCK")
        z < -8f -> wingAccentForRoom("CONTAINMENT LAB")
        x < -10f -> wingAccentForRoom("ARMORY BAY")
        x > 10f -> wingAccentForRoom("MEDICAL CORRIDOR")
        else -> wingAccentForRoom("MAIN ATRIUM")
    }

    private fun reportRendererError(message: String) {
        android.util.Log.e("GlGameRenderer", message)
        if (!rendererErrorReported) {
            rendererErrorReported = true
            onRendererError(message)
        }
    }

    private fun linkProgram(vsCode: String, fsCode: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsCode)
        val p = GLES20.glCreateProgram()
        if (vs == 0 || fs == 0) {
            // compileShader already surfaced the info log; never attach invalid shader ids
            reportRendererError("Shader compilation failed; renderer disabled (see logcat GlGameRenderer).")
            GLES20.glDeleteProgram(p)
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            return 0
        }
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            reportRendererError("Program link failed: $log")
            GLES20.glDeleteProgram(p)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            return 0
        }
        GLES20.glDetachShader(p, vs)
        GLES20.glDetachShader(p, fs)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return p
    }

    private fun compileShader(type: Int, code: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, code)
        GLES20.glCompileShader(s)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(s)
            reportRendererError("Shader compile failed ($type): $log")
            GLES20.glDeleteShader(s)
            return 0
        }
        return s
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }

    companion object {
        private val UNIT_PLANE_VERTS = floatArrayOf(
            -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0f, -0.5f, 0f, 1f, 0f, 16f, 0f,
            0.5f, 0f, 0.5f, 0f, 1f, 0f, 16f, 14f,
            -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0f, 0.5f, 0f, 1f, 0f, 16f, 14f,
            -0.5f, 0f, 0.5f, 0f, 1f, 0f, 0f, 14f
        )

        private val UNIT_CUBE_VERTS = floatArrayOf(
            -0.5f,-0.5f, 0.5f, 0f,0f,1f, 0f,1f,  0.5f,-0.5f, 0.5f, 0f,0f,1f, 1f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f, 1f,0f,
            -0.5f,-0.5f, 0.5f, 0f,0f,1f, 0f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f, 1f,0f, -0.5f, 0.5f, 0.5f, 0f,0f,1f, 0f,0f,
             0.5f,-0.5f,-0.5f, 0f,0f,-1f, 0f,1f, -0.5f,-0.5f,-0.5f, 0f,0f,-1f, 1f,1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f, 1f,0f,
             0.5f,-0.5f,-0.5f, 0f,0f,-1f, 0f,1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f, 1f,0f,  0.5f, 0.5f,-0.5f, 0f,0f,-1f, 0f,0f,
             0.5f,-0.5f, 0.5f, 1f,0f,0f, 0f,1f,  0.5f,-0.5f,-0.5f, 1f,0f,0f, 1f,1f,  0.5f, 0.5f,-0.5f, 1f,0f,0f, 1f,0f,
             0.5f,-0.5f, 0.5f, 1f,0f,0f, 0f,1f,  0.5f, 0.5f,-0.5f, 1f,0f,0f, 1f,0f,  0.5f, 0.5f, 0.5f, 1f,0f,0f, 0f,0f,
            -0.5f,-0.5f,-0.5f, -1f,0f,0f, 0f,1f, -0.5f,-0.5f, 0.5f, -1f,0f,0f, 1f,1f, -0.5f, 0.5f, 0.5f, -1f,0f,0f, 1f,0f,
            -0.5f,-0.5f,-0.5f, -1f,0f,0f, 0f,1f, -0.5f, 0.5f, 0.5f, -1f,0f,0f, 1f,0f, -0.5f, 0.5f,-0.5f, -1f,0f,0f, 0f,0f,
            -0.5f, 0.5f, 0.5f, 0f,1f,0f, 0f,1f,  0.5f, 0.5f, 0.5f, 0f,1f,0f, 1f,1f,  0.5f, 0.5f,-0.5f, 0f,1f,0f, 1f,0f,
            -0.5f, 0.5f, 0.5f, 0f,1f,0f, 0f,1f,  0.5f, 0.5f,-0.5f, 0f,1f,0f, 1f,0f, -0.5f, 0.5f,-0.5f, 0f,1f,0f, 0f,0f,
            -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0f,1f,  0.5f,-0.5f,-0.5f, 0f,-1f,0f, 1f,1f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f, 1f,0f,
            -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0f,1f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f, 1f,0f, -0.5f,-0.5f, 0.5f, 0f,-1f,0f, 0f,0f
        )
    }
}
