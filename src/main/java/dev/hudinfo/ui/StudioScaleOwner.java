package dev.hudinfo.ui;
/** Existing native Studio surfaces with a display-scale coordinate space. */
public interface StudioScaleOwner {default dev.hudinfo.config.HudConfig studioDraft(){return this instanceof ConfigScreen screen?screen.draft():null;}}
