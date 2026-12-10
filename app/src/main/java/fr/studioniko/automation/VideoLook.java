package fr.studioniko.automation;

/** Fixed, bounded SDR looks; neutral preserves the existing effect path. */
enum VideoLook {
    NEUTRAL("neutral", false, 1f, 1f, 1f, 0f, 0f),
    MONO("mono", true, 1f, 1f, 1f, 0f, 0f),
    WARM("warm", false, 1.06f, 1f, 0.94f, 0f, 0f),
    COOL("cool", false, 0.94f, 1f, 1.06f, 0f, 0f),
    CONTRAST("contrast", false, 1f, 1f, 1f, 0f, 0.15f),
    SOFT("soft", false, 1f, 1f, 1f, 0.03f, -0.12f);

    final String id;
    final boolean grayscale;
    final float red, green, blue, brightness, contrast;
    VideoLook(String id, boolean grayscale, float red, float green, float blue, float brightness, float contrast) {
        this.id=id;this.grayscale=grayscale;this.red=red;this.green=green;this.blue=blue;
        this.brightness=brightness;this.contrast=contrast;
    }
    static VideoLook parse(String id) {
        for (VideoLook look: values()) if (look.id.equals(id)) return look;
        throw new IllegalArgumentException("Look vidéo inconnu");
    }
    boolean hasColorScale(){return red!=1f||green!=1f||blue!=1f;}
}
