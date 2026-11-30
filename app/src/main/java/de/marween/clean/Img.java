package de.marween.clean;

final class Img {
    long id;
    String name = "", path = "", mime = "";
    int w, h;
    long size, modified, added;
    int camera;          // 1 = EXIF says it was taken by a camera
    int faces = -1;      // -1 = unknown
    float textArea;      // share of the image covered by recognised text
    int textChars;
    float sharp = -1;    // sharpness score, -1 = unknown
    int screen;          // 1 = exactly the phone's screen size
    int pinned;          // 1 = user said "keep"
    int video;           // 1 = video
    long duration;       // video length in ms
    float cartoon = -1;  // ML Kit label confidence for comics/cartoon, -1 = not analysed yet
    float flat;          // share of pixels in flat, untextured areas
    int tframes = -1;    // video: frames (of 5) with text in them, -1 = not analysed yet
    int mark;            // video: watermark like TikTok / @username found
    int colors;          // colour bins needed to cover 90 % of the picture
    int cat;             // computed, not stored
}
