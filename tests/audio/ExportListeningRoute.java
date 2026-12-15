import io.github.nanamimanatsu.mceft.audio.ListeningRoute;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Render comparison files without a sound card or a running game. Run from the repository root. */
public final class ExportListeningRoute {
    public static void main(String[] args) throws IOException {
        var folder = Files.createDirectories(Path.of("modules/build/reports/audio-preview"));
        var format = new AudioFormat(ListeningRoute.RATE, 16, 1, true, false);
        for (var mode : ListeningRoute.Mode.values()) {
            short[] samples = ListeningRoute.render(mode);
            var bytes = ByteBuffer.allocate(samples.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            bytes.asShortBuffer().put(samples);
            var file = folder.resolve(mode.name().toLowerCase(Locale.ROOT) + ".wav");
            try (var stream = new AudioInputStream(new ByteArrayInputStream(bytes.array()), format, samples.length)) {
                AudioSystem.write(stream, AudioFileFormat.Type.WAVE, file.toFile());
            }
            System.out.println(file);
        }
    }
}
