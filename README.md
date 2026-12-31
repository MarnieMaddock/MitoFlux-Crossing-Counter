# MitoFlux Counter

[![DOI](https://zenodo.org/badge/github/1284459675.svg)](https://doi.org/10.5281/zenodo.25820577)

A Fiji/ImageJ macro for manual quantification of mitochondrial flux in live-cell time-lapse microscopy. Allows users to count how many mitochondria cross a defined ROI.

The macro provides a guided workflow for counting mitochondrial crossing events across user-defined neurite reference lines. It standardises data collection by controlling playback, recording crossing counts, and exporting results in a consistent CSV format.

---

## Features

- Batch processing of TIFF time-lapse movies
- Interactive neurite selection using a maximum intensity projection
- Manual counting of mitochondrial crossing events during movie playback
- Pause, restart, undo and save controls during scoring
- Automatic calculation of:
  - Total crossing events
  - Crossings per minute
  - Recording duration
- Automatic export of results to a CSV file
- Annotated PNG snapshots showing all analysed neurites

---

## Requirements

- Fiji (ImageJ)
- Time-lapse TIFF movies

No additional plugins are required. Expects a single-channel movie.

---

## Installation

1. Download this repository.
2. Open Fiji.
3. Run one of the macros:

```
MitoFlux_Counter_F5-F9.groovy
```

or

```
MitoFlux_Counter_Alt1-5.groovy
```
The two macros are functionally identical. The only difference is the keyboard shortcuts used during scoring. Choose the version that best matches your keyboard layout or personal preference.

- `MitoFlux_Counter_Fkeys.ijm` – uses **F5–F9** shortcuts.
- `MitoFlux_Counter_AltKeys.ijm` – uses **Alt + 1–5** shortcuts.
---

## Workflow

1. Select the folder containing time-lapse TIFF movies.
2. Adjust brightness and contrast if required.
3. A maximum intensity projection is generated.
4. Draw a short line perpendicular to a neurite.
5. Play the movie and manually count mitochondria crossing the line.
6. Save the neurite result.
7. Repeat for additional neurites or continue to the next image.
8. Results are automatically written to:

```
MitoFlux_Results/
    MitoFlux_summary.csv
```

Annotated PNG images showing analysed neurites are also saved.

---

## Keyboard shortcuts

### F-key version

| Key | Function |
|-----|----------|
| F5 | Add crossing |
| F6 | Undo previous crossing |
| F7 | Pause / Resume |
| F8 | Restart movie |
| F9 | Save neurite |

### Alt-key version

| Key | Function |
|-----|----------|
| Alt + 1 | Add crossing |
| Alt + 2 | Undo previous crossing |
| Alt + 3 | Pause / Resume |
| Alt + 4 | Restart movie |
| Alt + 5 | Save neurite |

---

## Output

Each analysed neurite generates one row in `MitoFlux_summary.csv`.

Columns include:

- File
- NeuriteID
- Number of frames
- Frame interval (s)
- Recording duration (s)
- Recording duration (min)
- Total crossings
- Crossings per minute
- Line coordinates

---

## Recommended scoring guidelines

- Draw the counting line perpendicular to a straight neurite.
- Avoid branch points.
- Count only complete mitochondrial crossings. Do not count mitochondria that bounce on either side of the ROI consistently.
- Analyse each neurite once.
- Use the same scoring criteria throughout an experiment.

---
# Cite this Repo

Image analysis was performed using a custom Fiji/ImageJ macro (Maddock, 2026), with source code and documentation available on GitHub and the archived software available through Zenodo (https://doi.org/10.5281/zenodo.25820577).



## License

This project is released under the MIT License.
