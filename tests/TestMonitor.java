package com.diego.velocidadeinternet;

public class TestMonitor {
    static int passed;

    static void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        passed++;
    }

    public static void main(String[] args) {
        for (int seconds : new int[]{1, 2, 5, 10}) {
            check("intervalo ativo", Monitor.interval(seconds, true) == seconds * 1000L);
            check("tela apagada", Monitor.interval(seconds, false) == 15000L);
        }
        check("preferência inválida", Monitor.interval(-1, true) == 1000L);
        check("aumentar intervalo", Monitor.delay(10, true, false, 1500) == 8500);
        check("encurtar intervalo", Monitor.delay(1, true, false, 4000) == 0);
        check("apagar tela", Monitor.delay(1, false, false, 700) == 14300);
        check("acender após suspensão", Monitor.delay(5, true, true, 20000) == 0);
        check("evita leitura duplicada", Monitor.delay(5, true, true, 200) == 800);

        check("mesma taxa em 1 e 15 segundos", Monitor.smoothedRate(1000, 1000, 1000)
                == Monitor.smoothedRate(1000, 15000, 15000));
        check("atraso do sistema", Monitor.smoothedRate(0, 30500, 30500) == 600);

        Monitor.NotificationState state = new Monitor.NotificationState();
        check("primeiro ícone", state.needsIcon("0"));
        check("primeira publicação", state.update("0", "início", "hoje"));
        check("notificação idêntica", !state.update("0", "início", "hoje"));
        check("mesmo ícone", !state.needsIcon(Fmt.compact(100)));
        check("upload mudou", state.update("0", "upload", "hoje"));
        check("volume mudou", state.update("0", "upload", "novo"));
        check("ícone mudou", state.needsIcon(Fmt.compact(1024)));
        check("publica novo ícone", state.update("1K", "upload", "novo"));
        check("não redesenha", !state.needsIcon("1K"));

        Monitor.History h = new Monitor.History();
        h.reset(500);
        h.add(1500, 1, 2);
        h.add(6500, 3, 4);
        h.add(21500, 5, 6);
        check("intervalos mistos", h.pos == 21 && h.down[0] == 1 && h.down[5] == 3
                && h.up[6] == 6 && h.up[20] == 6 && h.up[21] == 0);
        h.add(22000, 7, 8);
        check("sem deriva de frações", h.pos == 22);
        h.add(63000, 9, 10);
        check("janela circular", h.pos == 3 && h.down[2] == 9 && h.down[3] == 3);
        h.add(3600000, 11, 12);
        for (int i = 0; i < 60; i++) {
            if (h.down[i] != 11 || h.up[i] != 12) throw new AssertionError("histórico antigo");
        }
        check("suspensão longa", h.pos == 3);
        h.reset(3601000);
        check("nova sessão", h.pos == 0 && h.down[59] == 0 && h.up[0] == 0);
        System.out.println(passed + " verificações passaram");
    }
}
