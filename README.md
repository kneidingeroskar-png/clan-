# CommunityCore – Fabric-Mod für Minecraft 1.21.11

Ranks, TPA, Homes und Clans in einem serverseitigen Mod.
Spieler brauchen den Mod **nicht** auf dem Client, er muss nur auf dem Server liegen (zusammen mit der Fabric API).
Funktioniert auch im Singleplayer bzw. im LAN.

## Bauen

Voraussetzung: JDK 21 oder neuer (falls der Build meckert: JDK 25).

```bash
./gradlew build        # Windows: gradlew.bat build
```

Die fertige Datei liegt danach unter `build/libs/communitycore-1.0.0.jar`.
Diese zusammen mit der [Fabric API](https://modrinth.com/mod/fabric-api) (für 1.21.11) in den `mods`-Ordner legen.

Ohne eigenes Setup: Projekt in ein GitHub-Repo hochladen – die mitgelieferte GitHub Action baut die .jar automatisch (Tab „Actions“ → Artifacts).

## Befehle

### Ranks
| Befehl | Wer | Beschreibung |
|---|---|---|
| `/rank list` | alle | Alle Ränge anzeigen |
| `/rank info [spieler]` | alle | Rang eines Spielers |
| `/rank set <spieler> <rang>` | OP | Rang vergeben |
| `/rank create <id> [prefix]` | OP | Neuer Rang, z. B. `/rank create elite &6[Elite] ` |
| `/rank delete <id>` | OP | Rang löschen (Spieler fallen auf den Standard-Rang zurück) |
| `/rank prefix <id> <prefix>` | OP | Prefix ändern (`-` = kein Prefix) |
| `/rank homes <id> <anzahl>` | OP | Max. Homes (-1 = unbegrenzt) |
| `/rank priority <id> <zahl>` | OP | Sortierung |
| `/rank chatcolors <id> true/false` | OP | Darf &-Farbcodes im Chat benutzen |
| `/rank cmd add <rang> <befehl>` | OP | Befehl für einen Rang freischalten, z. B. `/rank cmd add player ec` |
| `/rank cmd remove <rang> <befehl>` | OP | Befehl wegnehmen |
| `/rank cmd list <rang>` | OP | Freigeschaltete Befehle anzeigen |
| `/rank reload` | OP | Config + ranks.json neu laden |

Standard-Ränge: **player** (weiß, alle bekommen ihn am Anfang) und **admin** (rot, darf alles).
OPs haben automatisch den Admin-Rang und alle Befehle, solange sie OP sind.

Freischaltbare Befehle: `ec, tpa, tpahere, tpaccept, tpdeny, tpacancel, home, sethome, delhome, homes, clan, cc` oder `*` für alle.
Der Rang player hat am Anfang alle außer `ec`. Prefixe nutzen &-Farbcodes (`&c` rot, `&6` gold, `&l` fett …).
Rang-Prefix und Clan-Tag erscheinen im Chat und in der Tab-Liste.

### Enderkiste
`/ec` öffnet die eigene Enderkiste (muss pro Rang freigeschaltet werden). Admins: `/ec <spieler>` öffnet die Enderkiste eines anderen.

### TPA
`/tpa <spieler>`, `/tpahere <spieler>`, `/tpaccept [spieler]`, `/tpdeny [spieler]`, `/tpacancel`
Anfragen haben klickbare [Annehmen]/[Ablehnen]-Knöpfe und laufen nach 60 s ab.

### Homes
| Befehl | Beschreibung |
|---|---|
| `/home` | Öffnet das Home-Menü (Linksklick = teleportieren, Shift+Rechtsklick = löschen) |
| `/home <name>` | Direkt zum Home teleportieren, z. B. `/home base` |
| `/home add <name>` | Home an deiner Position setzen, z. B. `/home add base` |
| `/home delete <name>` | Home löschen |
| `/sethome`, `/delhome`, `/homes` | gehen weiterhin |

Die Anzahl hängt vom Rang ab (`/rank homes <rang> <anzahl>`). OPs haben kein Limit.

### Clans
| Befehl | Wer |
|---|---|
| `/clan create <name> <tag>` | alle |
| `/clan invite <spieler>` | Offizier+ |
| `/clan join <name>` | Eingeladene |
| `/clan leave` | Mitglieder |
| `/clan kick <mitglied>` | Offizier+ (nur niedrigere Rollen) |
| `/clan promote/demote <mitglied>` | Anführer |
| `/clan transfer <mitglied>` | Anführer |
| `/clan info [name]`, `/clan list` | alle |
| `/clan home` | Clan-Home-Menü öffnen |
| `/clan home <name>` | Direkt zum Clan-Home |
| `/clan sethome [name]`, `/clan delhome <name>` | Offizier+ |
| `/clan admin maxhomes <anzahl>` | OP – wie viele Clan-Homes jeder Clan haben darf (gleich für alle, Standard 3) |
| `/clan pvp` | Anführer – Friendly Fire an/aus (Standard: aus) |
| `/clan color <farbe>`, `/clan tag <tag>` | Anführer |
| `/clan disband` | Anführer (mit Bestätigung) |
| `/cc <nachricht>` oder `/clan chat` | Clan-Chat (ohne Text: Modus umschalten) |
| `/clan admin disband <name>` | OP |

## Dateien

- `config/communitycore/config.json` – Einstellungen (TPA-Timeout, Teleport-Wartezeit, Clan-Größe, Chat-Format …)
- `config/communitycore/ranks.json` – Ränge
- `<welt>/communitycore/players.json` – Spieler-Ränge, Homes
- `<welt>/communitycore/clans.json` – Clans

Teleports (TPA, Home, Clan-Home) haben standardmäßig 3 Sekunden Wartezeit und brechen ab, wenn man sich bewegt.
Einstellbar über `teleportDelaySeconds` (0 = sofort).
