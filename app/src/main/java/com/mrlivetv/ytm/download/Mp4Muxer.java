package com.mrlivetv.ytm.download;

import com.coremedia.iso.boxes.Container;
import com.googlecode.mp4parser.authoring.Movie;
import com.googlecode.mp4parser.authoring.Track;
import com.googlecode.mp4parser.authoring.builder.DefaultMp4Builder;
import com.googlecode.mp4parser.authoring.container.mp4.MovieCreator;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;

/**
 * Merges a video-only MP4 (AVC) stream with an M4A (AAC) audio stream into one MP4 file.
 * Pure Java (mp4parser), so no ffmpeg is needed on the device.
 */
public final class Mp4Muxer {
    private Mp4Muxer() {}

    public static void merge(String videoPath, String audioPath, String outPath) throws Exception {
        Movie video = MovieCreator.build(videoPath);
        Movie audio = MovieCreator.build(audioPath);
        Movie result = new Movie();
        for (Track t : video.getTracks()) {
            if ("vide".equals(t.getHandler())) result.addTrack(t);
        }
        for (Track t : audio.getTracks()) {
            if ("soun".equals(t.getHandler())) result.addTrack(t);
        }
        if (result.getTracks().size() < 2) {
            throw new IllegalStateException("Missing audio or video track for merge");
        }
        Container out = new DefaultMp4Builder().build(result);
        File outFile = new File(outPath);
        if (outFile.exists()) outFile.delete();
        try (RandomAccessFile raf = new RandomAccessFile(outFile, "rw");
             FileChannel fc = raf.getChannel()) {
            out.writeContainer(fc);
        }
    }
}
