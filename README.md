# Level = Border 🛡️

Ein einzigartiges Spigot/Paper-Plugin für Minecraft Challenges, bei dem der Bewegungsradius des Spielers direkt an sein Level gekoppelt ist.

## 🌟 Features

* **Level-basierte Border:** Dein Bewegungsradius wächst mit jedem erreichten Level (1 Block pro Level).
* **Virtuelle Border:** Verwendet Partikel-Effekte anstelle der physischen WorldBorder.
    * **Vorteil:** Mobs, Tiere und Items können die Border frei passieren, nur der Spieler ist eingesperrt.
* **Abbauschutz:** Blöcke außerhalb der Border können weder abgebaut noch platziert werden.
* **Smart-Start Logik:** Merkt sich den Ursprungspunkt. Ein Neustart der Challenge teleportiert dich zurück ins Zentrum, falls du weggelaufen bist.
* **Nether-Support:** Beim ersten Betreten des Nethers wird die Border automatisch auf das Portal zentriert.
* **Anti-Softlock:** Automatischer Respawn am Challenge-Zentrum, um nicht außerhalb einer kleinen Border festzustecken.
* **Actionbar-GUI:** Zeit und aktuelles Level-Ziel werden dezent über dem Inventar angezeigt.

## 🎮 Commands

| Command | Beschreibung |
| :--- | :--- |
| `/challenge start` | Startet den Timer und aktiviert die Border-Sperre. |
| `/challenge pause` | Pausiert den Timer und das Zählen der Zeit. |
| `/challenge stop` | Deaktiviert die Sperre (Timer bleibt erhalten). |
| `/challenge reset` | Setzt Level, Zeit und Startposition komplett zurück. |
| `/challenge timer` | Schaltet die Sichtbarkeit der Actionbar-Anzeige um. |
| `/challenge info` | Zeigt das bisher höchste erreichte Level im Chat an. |

## 🛠️ Installation

1. Lade die `LevelGleichBorder.jar` herunter.
2. Schiebe die Datei in deinen `plugins` Ordner auf dem Server.
3. Starte den Server neu oder lade die Plugins.
4. Nutze `/challenge start`, um dein Abenteuer zu beginnen!

## ⚙️ Technische Details

* **API:** Paper-API 1.21.1
* **Java-Version:** 21
* **Visualisierung:** Rote Staub-Partikel (Dust), die dynamisch um den Spieler gerendert werden.
* **Physik:** Nutzt Velocity-Vektoren für einen sanften Rückstoß an den Border-Kanten.

---
*Erstellt für die ultimative Level-Challenge! Viel Erfolg!*