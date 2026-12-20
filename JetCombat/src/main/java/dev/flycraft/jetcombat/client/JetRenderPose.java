package dev.flycraft.jetcombat.client;

import org.joml.Quaternionf;

public interface JetRenderPose {
    Quaternionf jetcombat$getPose();
    void jetcombat$setPose(Quaternionf pose);
}
