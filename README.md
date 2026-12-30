# PDFly — private, offline Android PDF annotator

PDFly is a small Android app project with no ads, analytics, accounts, or network permission. It opens PDFs through Android's document picker and keeps the original file untouched. Edited copies are exported to a location selected by the user.

## Current MVP features

- Open local PDF files using Android's Storage Access Framework.
- Render and navigate multi-page PDFs.
- Place new text on a page (text overlay; it does not rewrite existing PDF text).
- Add rectangular translucent highlights by dragging.
- Draw freehand ink/signature-like marks.
- Undo the most recent mark on the current page.
- Save a separate annotated PDF copy, preserving the original document.
- Annotations are retained per page while navigating.
- No ads, tracking, account, or internet permission.

## Not implemented yet

This first build is an annotation MVP, not a full PDF content editor. It cannot directly modify or erase existing text, edit embedded images, reorder/delete/rotate pages, fill interactive forms, or merge/split documents. Freehand marks can be used for a handwritten signature, but there is no dedicated signature capture workflow yet. Scanned-PDF OCR is not included.

## Build the APK

Open this folder in Android Studio (Giraffe or newer), allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The debug APK is generated at:

`app/build/outputs/apk/debug/app-debug.apk`

Alternatively, push this project to a GitHub repository and run the **Build PDFly APK** workflow from the Actions tab. It uploads `app-debug.apk` as an artifact.

## Technical notes

- Kotlin + Android Views.
- Android `PdfRenderer` for display.
- PDFBox-Android for writing annotations into a copy.
- Minimum Android version: Android 8.0 (API 26).
- Compile/target SDK: 35.
