#@ File(label="Choose source directory", style="directory") srcDir

import ij.IJ
import ij.ImagePlus
import ij.gui.Line
import ij.gui.Overlay
import ij.gui.TextRoi
import ij.gui.WaitForUserDialog
import ij.plugin.ZProjector

import java.awt.Color
import java.awt.Font
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import javax.swing.Timer
import java.util.concurrent.CountDownLatch
import ij.gui.GenericDialog

// ---------------------------
// User settings
// ---------------------------
int playbackDelayMs = 250   // larger = slower playback
boolean closeMovieAfterSave = true
boolean closeReferenceAfterLine = true

// ---------------------------
// Results setup
// ---------------------------
File resultsDir = new File(srcDir, "MitoFlux_Results")
if (!resultsDir.exists()) resultsDir.mkdirs()

File resultsFile = new File(resultsDir, "MitoFlux_summary.csv")
if (!resultsFile.exists()) {
    resultsFile << "File,NeuriteID,Frames,FrameInterval_s,Duration_s,Duration_min,TotalCrossings,CrossingsPerMin,X1,Y1,X2,Y2\n"
}

// ---------------------------
// Helpers
// ---------------------------
def tifFiles = srcDir.listFiles().findAll { f ->
    f.isFile() && (f.name.toLowerCase().endsWith(".tif") || f.name.toLowerCase().endsWith(".tiff"))
}.sort { a, b -> a.name <=> b.name }

if (tifFiles.isEmpty()) {
    IJ.error("No .tif or .tiff files found in:\n" + srcDir.getAbsolutePath())
    return
}

IJ.log("Number of tif files found: " + tifFiles.size())
tifFiles.each { IJ.log(it.getAbsolutePath()) }


def getFrameCount = { ImagePlus imp ->
    int nFrames = imp.getNFrames()
    if (nFrames > 1) return nFrames
    return imp.getStackSize()
}

def setMoviePosition = { ImagePlus imp, int frame ->
    if (imp.getNFrames() > 1) {
        imp.setT(frame)
    } else {
        imp.setSlice(frame)
    }
}

def getFrameIntervalSeconds = { ImagePlus imp ->
    double fi = imp.getCalibration()?.frameInterval ?: 0.0
    if (fi <= 0) {
        String val = IJ.getString(
            "Frame interval not detected for:\n${imp.getTitle()}\nEnter frame interval in seconds:",
            "5.0"
        )
        try {
            fi = Double.parseDouble(val)
        } catch (Exception e) {
            fi = 5.0
        }
    }
    return fi
}

def makeReferenceProjection = { ImagePlus imp ->
    ImagePlus dup = imp.duplicate()
    ZProjector zp = new ZProjector(dup)
    zp.setMethod(ZProjector.MAX_METHOD)
    zp.doProjection()
    ImagePlus ref = zp.getProjection()
    ref.setTitle("Reference_" + imp.getTitle())
    dup.close()
    return ref
}
def makeOverlay = { double x1, double y1, double x2, double y2, String statusText, Overlay previousLines = null ->
    Overlay ov = new Overlay()

    // Add previously scored neurite lines first
    if (previousLines != null) {
        for (int i = 0; i < previousLines.size(); i++) {
            ov.add(previousLines.get(i))
        }
    }

    // Add current active counting line
    Line line = new Line(x1, y1, x2, y2)
    line.setStrokeColor(Color.cyan)
    line.setStrokeWidth(2.0)
    ov.add(line)

    TextRoi txt = new TextRoi(10, 10, statusText, new Font("SansSerif", Font.BOLD, 10))
    txt.setStrokeColor(Color.yellow)
    ov.add(txt)

    return ov
}

def askNextAction = { String imageName, int neuriteIndex ->
    GenericDialog gd = new GenericDialog("Next step")
    gd.addMessage("Finished scoring neurite_" + neuriteIndex + " in:\n" + imageName + "\n\nWhat would you like to do?")
    gd.enableYesNoCancel("Another neurite", "Next image")
    gd.showDialog()

    if (gd.wasCanceled()) return "cancel"
    if (gd.wasOKed()) return "another"
    return "next"
}

def saveAnnotatedSnapshot = { ImagePlus imp, Overlay savedLinesOverlay, File outDir ->
    if (savedLinesOverlay == null || savedLinesOverlay.size() == 0) return

    ImagePlus snap = imp.duplicate()
    setMoviePosition(snap, 1)
    snap.setOverlay(savedLinesOverlay)

    ImagePlus flat = snap.flatten()

    String baseName = imp.getTitle()
    String lowerName = baseName.toLowerCase()
    if (lowerName.endsWith(".tiff")) {
        baseName = baseName.substring(0, baseName.length() - 5)
    } else if (lowerName.endsWith(".tif")) {
        baseName = baseName.substring(0, baseName.length() - 4)
    }

    File outFile = new File(outDir, baseName + "_neurite_lines.png")
    IJ.saveAs(flat, "PNG", outFile.getAbsolutePath())

    flat.close()
    snap.close()
}

// ---------------------------
// Main loop
// ---------------------------
boolean stopAll = false

for (File f : tifFiles) {
    if (stopAll) break

    ImagePlus imp = IJ.openImage(f.getAbsolutePath())
    if (imp == null) {
        IJ.log("Could not open: " + f.getName())
        continue
    }
    IJ.log("Opening file: " + f.getAbsolutePath())

    imp.show()

    def win = imp.getWindow()
    def canvas = imp.getCanvas()

    win.toFront()
    win.requestFocus()
    canvas.requestFocus()
    canvas.requestFocusInWindow()

    int frames = getFrameCount(imp)
    double frameInterval = getFrameIntervalSeconds(imp)
    double durationSec = frames * frameInterval
    double durationMin = durationSec / 60.0

    IJ.run(imp, "Enhance Contrast", "saturated=0.35")
    new WaitForUserDialog(
        "Adjust image if needed",
        "Adjust brightness/contrast if needed for:\n${imp.getTitle()}\n\nThen press OK."
    ).show()

	Overlay savedLinesOverlay = new Overlay()
    int neuriteIndex = 1
    boolean nextImage = false

    while (!nextImage && !stopAll) {

        // Reference projection for this neurite
        ImagePlus ref = makeReferenceProjection(imp)
        ref.show()
        ref.getWindow().toFront()
        ref.getWindow().requestFocus()
        ref.getCanvas().requestFocus()
        ref.getCanvas().requestFocusInWindow()

        IJ.setTool("line")
        new WaitForUserDialog(
            "Draw counting line",
            "Draw ONE short straight line perpendicular to a neurite.\n" +
            "This will be saved as neurite_" + neuriteIndex + ".\n" +
            "Use a straight, non-branching neurite segment.\n\n" +
            "Then press OK."
        ).show()

        def roi = ref.getRoi()
        if (!(roi instanceof Line)) {
            IJ.error("You did not draw a straight line for:\n" + imp.getTitle())
            try { ref.close() } catch (Exception ignored) {}

            String choice = askNextAction(imp.getTitle(), neuriteIndex)
            if (choice == "another") {
                continue
            } else if (choice == "next") {
                nextImage = true
                break
            } else if (choice == "cancel") {
                stopAll = true
                break
            }
        }

        double x1 = roi.x1d
        double y1 = roi.y1d
        double x2 = roi.x2d
        double y2 = roi.y2d

        if (closeReferenceAfterLine) {
            ref.close()
        }

        final Map state = [
            count    : 0,
            frame    : 1,
            paused   : false,
            finished : false
        ]

        setMoviePosition(imp, 1)
        imp.setOverlay(makeOverlay(
            x1, y1, x2, y2,
            "PLAYING | neurite_${neuriteIndex} | F5=count  F6=undo  F7=pause  F8=restart  F9=save | Count: 0",
            savedLinesOverlay
        ))
        imp.updateAndDraw()

        win.toFront()
        win.requestFocus()
        canvas.requestFocus()
        canvas.requestFocusInWindow()

        CountDownLatch latch = new CountDownLatch(1)

        Timer timer = new Timer(playbackDelayMs, null)
        timer.addActionListener({ e ->
            if (!state.paused && !state.finished) {
                setMoviePosition(imp, state.frame)
                state.frame++

                if (state.frame > frames) {
                    state.frame = frames
                    state.paused = true
                    imp.setOverlay(makeOverlay(
                        x1, y1, x2, y2,
                        "END reached | neurite_${neuriteIndex} | F5=count  F6=undo  F7=resume  F8=restart  F9=save | Count: ${state.count}",
                    	savedLinesOverlay
                    ))
                    imp.updateAndDraw()
                }
            }
        } as java.awt.event.ActionListener)

        KeyEventDispatcher dispatcher = new KeyEventDispatcher() {
            @Override
            boolean dispatchKeyEvent(KeyEvent e) {
                if (state.finished) return false
                if (e.getID() != KeyEvent.KEY_PRESSED) return false

                int code = e.getKeyCode()
                boolean handled = false

                if (code == KeyEvent.VK_F5) {
                    state.count++
                    handled = true
                } else if (code == KeyEvent.VK_F6) {
                    state.count = Math.max(0, state.count - 1)
                    handled = true
                } else if (code == KeyEvent.VK_F7) {
                    state.paused = !state.paused
                    handled = true
                } else if (code == KeyEvent.VK_F8) {
                    state.frame = 1
                    state.paused = false
                    setMoviePosition(imp, 1)
                    handled = true
                } else if (code == KeyEvent.VK_F9) {
                    state.finished = true
                    timer.stop()
                    latch.countDown()
                    handled = true
                }

                if (handled) {
                    String pausedText = state.paused ? "PAUSED" : "PLAYING"
                    imp.setOverlay(makeOverlay(
                        x1, y1, x2, y2,
                        "${pausedText} | neurite_${neuriteIndex} | F5=count  F6=undo  F7=pause/resume  F8=restart  F9=save | Count: ${state.count}",
                    	savedLinesOverlay
                    ))
                    imp.updateAndDraw()
                    return true
                }

                return false
            }
        }

        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)

        IJ.showStatus("Focus the movie window, then use F5/F6/F7/F8/F9")
        new WaitForUserDialog(
            "Scoring instructions",
            "Scoring neurite_${neuriteIndex} in:\n${imp.getTitle()}\n\n" +
            "Focus the movie window and use:\n\n" +
            "F5 = add one crossing\n" +
            "F6 = undo last crossing\n" +
            "F7 = pause/resume\n" +
            "F8 = restart movie from frame 1\n" +
            "F9 = save this neurite result\n\n" +
            "Only count clear full crossings across the line.\n\n" +
            "Press OK to start."
        ).show()

        win.toFront()
        win.requestFocus()
        canvas.requestFocus()
        canvas.requestFocusInWindow()

        timer.start()
        latch.await()

        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher)

        double crossingsPerMin = durationMin > 0 ? state.count / durationMin : 0.0

        String outLine = [
            f.getName(),
            "neurite_" + neuriteIndex,
            frames,
            frameInterval,
            durationSec,
            durationMin,
            state.count,
            crossingsPerMin,
            x1, y1, x2, y2
        ].join(",") + "\n"

        resultsFile << outLine

        IJ.log("Saved: ${f.getName()} | neurite_${neuriteIndex} | crossings=${state.count} | crossings/min=${crossingsPerMin}")

		Line savedLine = new Line(x1, y1, x2, y2)
		savedLine.setStrokeColor(Color.magenta)
		savedLine.setStrokeWidth(2.0)
		savedLinesOverlay.add(savedLine)
		TextRoi label = new TextRoi((int)x1 + 3, (int)y1 + 3, "N" + neuriteIndex, new Font("SansSerif", Font.BOLD, 10))
		label.setStrokeColor(Color.magenta)
		savedLinesOverlay.add(label)

		imp.killRoi()
		imp.setOverlay(savedLinesOverlay)
		imp.updateAndDraw()

        String choice = askNextAction(imp.getTitle(), neuriteIndex)

		if (choice == "another") {
		    neuriteIndex++
		} else if (choice == "next") {
		    saveAnnotatedSnapshot(imp, savedLinesOverlay, resultsDir)
		    nextImage = true
		} else if (choice == "cancel") {
		    saveAnnotatedSnapshot(imp, savedLinesOverlay, resultsDir)
		    stopAll = true
		}
    }

    if (closeMovieAfterSave) {
        imp.close()
    }
}

IJ.showMessage("Done", "Finished processing movies.\nResults saved to:\n" + resultsFile.getAbsolutePath())