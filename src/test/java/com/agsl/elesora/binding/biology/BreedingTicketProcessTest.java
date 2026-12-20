package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class BreedingTicketProcessTest {
    @TempDir Path directory;

    @Test
    void forcedProcessTerminationDoesNotChangeAForcedTicket() throws Exception {
        Path file = directory.resolve("ticket.bin");
        assertEquals(73, run("write", file).exit());
        byte[] saved = Files.readAllBytes(file);
        var first = run("read", file);
        assertEquals(0, first.exit(), first.output());
        assertTrue(first.output().contains("TICKET_RESTORED"));
        var second = run("read", file);
        assertEquals(0, second.exit(), second.output());
        assertArrayEquals(saved, Files.readAllBytes(file));
    }

    private static Result run(String mode, Path file) throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path main = Path.of(BreedingTicketCodec.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path tests = Path.of(BreedingTicketProcessProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var process = new ProcessBuilder(java.toString(), "-cp", main + File.pathSeparator + tests,
                BreedingTicketProcessProbe.class.getName(), mode, file.toString()).redirectErrorStream(true).start();
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            process.waitFor();
            fail("Ticket subprocess timed out");
        }
        return new Result(process.exitValue(), new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    }

    private record Result(int exit, String output) {
    }
}
