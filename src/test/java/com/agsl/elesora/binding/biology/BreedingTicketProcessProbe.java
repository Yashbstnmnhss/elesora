package com.agsl.elesora.binding.biology;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class BreedingTicketProcessProbe {
    private BreedingTicketProcessProbe() {
    }

    static BreedingPreflight.Ticket ticket() {
        var first = new TreeMap<>(Map.of("x", new HeredityPlan.Alleles("a", "b")));
        var second = new TreeMap<>(Map.of("x", new HeredityPlan.Alleles("c", "d")));
        var firstId = new UUID(0, 2);
        var secondId = new UUID(0, 3);
        var context = new BreedingEventPlan.Context(1, -9, 3, new UUID(0, 1), firstId, secondId, 2);
        var candidate = BreedingEventPlan.plan(context, first, second, 2, 32).orElseThrow();
        return BreedingPreflight.prepare(candidate, new BreedingPreflight.Parent(firstId, 1, 2, first),
                new BreedingPreflight.Parent(secondId, 3, 4, second), 2, 32).orElseThrow();
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.exit(2);
        }
        Path path = Path.of(args[1]);
        if (args[0].equals("write")) {
            byte[] bytes = BreedingTicketCodec.encode(ticket(), 2, 32, 1024).orElseThrow();
            try (var channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                var data = ByteBuffer.wrap(bytes);
                while (data.hasRemaining()) {
                    channel.write(data);
                }
                channel.force(true);
                Runtime.getRuntime().halt(73);
            }
        }
        if (args[0].equals("read")
                && BreedingTicketCodec.decode(Files.readAllBytes(path), 2, 32, 1024)
                .filter(ticket()::equals).isPresent()) {
            System.out.println("TICKET_RESTORED");
            return;
        }
        System.exit(3);
    }
}
