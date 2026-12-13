# Hinweise für Claude

## Modellwahl (kosteneffizient, mit Eskalation)

Die Grundeinstellung steht in `.claude/settings.json`: Sonnet als Hauptmodell, Opus als Advisor, Haiku für Subagenten.

- **Coden:** Standardmäßig mit Sonnet arbeiten. Bei hartnäckigen Fehlern, die sich nicht lösen lassen, oder bei Anforderungen, die Sonnet nicht zufriedenstellend schafft, zuerst den Advisor (Opus) fragen. Hilft das nicht, für diese Aufgabe auf Opus wechseln oder einen Subagenten mit `model: "opus"` starten.
- **Einfache Agentenaufgaben und Recherche:** Subagenten auf Haiku laufen lassen (Standard). Ist das Ergebnis lückenhaft, falsch oder qualitativ ungenügend, dieselbe Aufgabe mit `model: "sonnet"` wiederholen, notfalls mit `model: "opus"`.
- Nur eskalieren, wenn es nötig ist. Danach wieder zum günstigeren Modell zurückkehren.
- Dem Nutzer kurz sagen, wann und warum auf ein stärkeres Modell gewechselt wurde.
