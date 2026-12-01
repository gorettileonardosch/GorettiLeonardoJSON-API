package gorettileonardojson.api;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

public class PokeShowdownGame {

    private static final int TEAM_SIZE = 6;
    private static final int LEVEL = 50;
    private static final int MAX_TURNS = 100;

    private final PokeApiPokemonSource source;
    private final Scanner input;
    private final Random random = new Random();
    private boolean dynamaxUsed;
    private boolean zMoveUsed;
    private boolean transformationUsed;

    public PokeShowdownGame(PokeApiPokemonSource source, Scanner input) {
        this.source = source;
        this.input = input;
    }

    public void play() throws IOException, InterruptedException {
        System.out.println("\nGenerazione delle squadre casuali tramite PokeAPI...");
        Team player = createTeam(source.createRandomTeam(random));
        Team opponent = createTeam(source.createRandomTeam(random));
        printTeam("La tua squadra", player);
        printTeam("Squadra del bot", opponent);
        System.out.println("\nInizia la sfida! Le mosse e le statistiche vengono caricate da PokeAPI.");

        int turn = 1;
        while (player.hasPokemonAlive() && opponent.hasPokemonAlive() && turn <= MAX_TURNS) {
            Combatant playerPokemon = player.activePokemon();
            Combatant botPokemon = opponent.activePokemon();
            System.out.printf("%n--- Turno %d ---%n", turn++);
            printStatus("Tu", playerPokemon);
            printStatus("Bot", botPokemon);

            BattleMove playerMove = chooseMove(playerPokemon);
            String special = chooseSpecialAction();
            BattleMove botMove = randomMove(botPokemon);

            if (playerPokemon.pokemon.getBaseStat("speed")
                    >= botPokemon.pokemon.getBaseStat("speed")) {
                takeTurn(playerPokemon, botPokemon, playerMove, special, "Tu");
                if (botPokemon.isAlive()) {
                    takeTurn(botPokemon, playerPokemon, botMove, "n", "Bot");
                }
            } else {
                takeTurn(botPokemon, playerPokemon, botMove, "n", "Bot");
                if (playerPokemon.isAlive()) {
                    takeTurn(playerPokemon, botPokemon, playerMove, special, "Tu");
                }
            }
        }

        if (player.hasPokemonAlive() && opponent.hasPokemonAlive()) {
            System.out.println("\nLa sfida termina in pareggio dopo " + MAX_TURNS + " turni.");
        } else {
            System.out.println(player.hasPokemonAlive()
                    ? "\nHai vinto la sfida!" : "\nIl bot ha vinto la sfida.");
        }
    }

    private Team createTeam(List<Pokemon> pokemon) {
        List<Combatant> team = new ArrayList<>();
        for (Pokemon member : pokemon) {
            List<PokemonMove> moves = new ArrayList<>(member.moves);
            Collections.shuffle(moves, random);
            List<PokemonMove> selectedMoves = moves.subList(0, Math.min(4, moves.size()));
            team.add(new Combatant(member, selectedMoves));
        }
        if (team.size() != TEAM_SIZE) {
            throw new IllegalStateException("PokeAPI non ha restituito una squadra completa.");
        }
        return new Team(team);
    }

    private void printTeam(String title, Team team) {
        System.out.println("\n" + title + ":");
        for (int i = 0; i < team.members.size(); i++) {
            Combatant combatant = team.members.get(i);
            String moves = combatant.moves.stream()
                    .map(move -> displayName(move.move.name))
                    .reduce((first, second) -> first + ", " + second)
                    .orElse("nessuna mossa");
            System.out.printf("%d. %s - mosse: %s%n",
                    i + 1, combatant.pokemon.getDisplayName(), moves);
        }
    }

    private void printStatus(String owner, Combatant combatant) {
        System.out.printf("%s: %s - PS %d/%d%n", owner,
                combatant.pokemon.getDisplayName(), combatant.hp, combatant.maxHp);
    }

    private BattleMove chooseMove(Combatant combatant) throws IOException, InterruptedException {
        while (true) {
            System.out.println("Scegli una mossa:");
            for (int i = 0; i < combatant.moves.size(); i++) {
                System.out.printf("%d. %s%n", i + 1,
                        displayName(combatant.moves.get(i).move.name));
            }
            System.out.print("Scelta: ");
            String selection = input.nextLine().strip();
            try {
                int index = Integer.parseInt(selection) - 1;
                if (index >= 0 && index < combatant.moves.size()) {
                    return source.getMove(combatant.moves.get(index).move.name);
                }
            } catch (NumberFormatException ignored) {
            }
            System.out.println("Scelta non valida.");
        }
    }

    private String chooseSpecialAction() {
        System.out.print("Trasformazione (n=nessuna, d=Dynamax, z=Mossa Z, m=Mega, g=Gigamax): ");
        String selection = input.nextLine().strip().toLowerCase();
        return switch (selection) {
            case "d", "z", "m", "g" -> selection;
            default -> "n";
        };
    }

    private BattleMove randomMove(Combatant combatant) throws IOException, InterruptedException {
        PokemonMove selected = combatant.moves.get(random.nextInt(combatant.moves.size()));
        return source.getMove(selected.move.name);
    }

    private void takeTurn(Combatant attacker, Combatant defender, BattleMove move,
            String special, String owner) throws IOException, InterruptedException {
        int movePower = move.power;
        if (movePower <= 0 && move.damageClass != null
                && !"status".equals(move.damageClass.name)) {
            movePower = 60;
        }
        if (special.equals("d") && owner.equals("Tu")) {
            if (dynamaxUsed) {
                System.out.println("Dynamax già usato: il Pokémon resta nella forma normale.");
            } else {
                activateDynamax(attacker);
            }
        } else if (special.equals("z") && owner.equals("Tu")) {
            if (zMoveUsed) {
                System.out.println("La Mossa Z è già stata usata: attacco normale.");
            } else {
                zMoveUsed = true;
                movePower = zMovePower(movePower);
                if (movePower > 0) {
                    System.out.println("La mossa diventa una Mossa Z!");
                } else {
                    System.out.println("La mossa di stato non può diventare una Mossa Z offensiva.");
                }
            }
        } else if ((special.equals("m") || special.equals("g")) && owner.equals("Tu")) {
            boolean gigantamax = special.equals("g");
            if (gigantamax && dynamaxUsed) {
                System.out.println("Dynamax/Gigamax già usato in questa sfida.");
            } else if (!gigantamax && transformationUsed) {
                System.out.println("Hai già usato una Mega in questa sfida.");
            } else {
                Pokemon form = source.findBattleForm(attacker.pokemon, gigantamax);
                if (form == null) {
                    System.out.println(gigantamax
                            ? "Questo Pokémon non ha una forma Gigamax disponibile."
                            : "Questo Pokémon non ha una forma Mega disponibile.");
                } else {
                    int oldMaxHp = attacker.maxHp;
                    int oldHp = attacker.hp;
                    Pokemon oldPokemon = attacker.pokemon;
                    attacker.pokemon = form;
                    attacker.maxHp = calculateMaxHp(form);
                    System.out.println(attacker.pokemon.getDisplayName() + " si trasforma!");
                    attacker.hp = Math.max(1, oldHp * attacker.maxHp / oldMaxHp);
                    if (gigantamax) {
                        attacker.dynamaxOriginalForm = oldPokemon;
                        attacker.dynamaxOriginalMaxHp = oldMaxHp;
                        activateDynamax(attacker);
                    } else {
                        transformationUsed = true;
                    }
                }
            }
        }

        System.out.printf("%s: %s usa %s!%n", owner,
                attacker.pokemon.getDisplayName(), displayName(move.name));
        if (move.accuracy > 0 && random.nextInt(100) >= move.accuracy) {
            System.out.println("La mossa manca il bersaglio.");
        } else if (movePower <= 0 || move.damageClass == null
                || "status".equals(move.damageClass.name)) {
            int healingPercent = move.meta == null ? 0 : move.meta.healing;
            if (healingPercent > 0) {
                int healing = Math.max(1, attacker.maxHp * healingPercent / 100);
                attacker.hp = Math.min(attacker.maxHp, attacker.hp + healing);
                System.out.printf("Mossa di stato: %s recupera %d PS.%n",
                        attacker.pokemon.getDisplayName(), healing);
            } else {
                System.out.println("Mossa di stato: effetto non simulato nel prototipo.");
            }
        } else {
            int damage = calculateDamage(attacker, defender, move, movePower);
            if (attacker.dynamaxTurns > 0) {
                damage = (int) Math.round(damage * 1.5);
            }
            defender.hp = Math.max(0, defender.hp - damage);
            if (damage == 0) {
                System.out.printf("Non ha effetto. PS avversari: %d/%d.%n",
                        defender.hp, defender.maxHp);
            } else {
                System.out.printf("Infligge %d danni. PS avversari: %d/%d.%n",
                        damage, defender.hp, defender.maxHp);
            }
            if (!defender.isAlive()) {
                System.out.println(defender.pokemon.getDisplayName() + " è esausto!");
            }
        }

        if (attacker.dynamaxTurns > 0 && --attacker.dynamaxTurns == 0) {
            attacker.maxHp /= 2;
            attacker.hp = Math.min(attacker.hp, attacker.maxHp);
            if (attacker.dynamaxOriginalForm != null) {
                attacker.pokemon = attacker.dynamaxOriginalForm;
                attacker.maxHp = attacker.dynamaxOriginalMaxHp;
                attacker.hp = Math.min(attacker.hp, attacker.maxHp);
                attacker.dynamaxOriginalForm = null;
            }
            System.out.println(attacker.pokemon.getDisplayName() + " torna alla forma normale.");
        }
    }

    private void activateDynamax(Combatant combatant) {
        dynamaxUsed = true;
        combatant.maxHp *= 2;
        combatant.hp *= 2;
        combatant.dynamaxTurns = 3;
        System.out.println(combatant.pokemon.getDisplayName() + " si dynamaxizza!");
    }

    private int calculateDamage(Combatant attacker, Combatant defender,
            BattleMove move, int power) throws IOException, InterruptedException {
        boolean physical = move.damageClass.name.equals("physical");
        int attack = calculateBattleStat(attacker.pokemon.getBaseStat(
                physical ? "attack" : "special-attack"));
        int defense = calculateBattleStat(defender.pokemon.getBaseStat(
                physical ? "defense" : "special-defense"));
        int damage = (int) (((2 * LEVEL / 5 + 2) * power
                * Math.max(1, attack) / Math.max(1, defense) / 50.0) + 2);
        if (move.type != null && attacker.pokemon.types != null
                && attacker.pokemon.types.stream().anyMatch(type -> type.type != null
                && move.type.name.equals(type.type.name))) {
            damage = (int) Math.round(damage * 1.5);
        }
        if (move.type != null) {
            double effectiveness = source.getTypeEffectiveness(move.type.name, defender.pokemon);
            if (effectiveness == 0) {
                return 0;
            }
            damage = (int) Math.round(damage * effectiveness);
        }
        return Math.max(1, damage);
    }

    private int calculateMaxHp(Pokemon pokemon) {
        return (2 * pokemon.getBaseStat("hp") + 31) * LEVEL / 100 + LEVEL + 10;
    }

    private int calculateBattleStat(int baseStat) {
        return (2 * baseStat + 31) * LEVEL / 100 + 5;
    }

    private static int zMovePower(int basePower) {
        if (basePower <= 0) {
            return 0;
        }
        if (basePower <= 55) {
            return 100;
        }
        if (basePower <= 65) {
            return 120;
        }
        if (basePower <= 75) {
            return 140;
        }
        if (basePower <= 85) {
            return 160;
        }
        if (basePower <= 95) {
            return 175;
        }
        if (basePower <= 100) {
            return 180;
        }
        if (basePower <= 110) {
            return 185;
        }
        if (basePower <= 120) {
            return 190;
        }
        if (basePower <= 130) {
            return 195;
        }
        return 200;
    }

    private static String displayName(String name) {
        if (name == null || name.isBlank()) {
            return "sconosciuta";
        }
        String[] parts = name.replace('-', ' ').split(" ");
        StringBuilder displayName = new StringBuilder();
        for (String part : parts) {
            if (!displayName.isEmpty()) {
                displayName.append(' ');
            }
            displayName.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return displayName.toString();
    }

    private static class Team {
        private final List<Combatant> members;

        private Team(List<Combatant> members) {
            this.members = members;
        }

        private boolean hasPokemonAlive() {
            return members.stream().anyMatch(Combatant::isAlive);
        }

        private Combatant activePokemon() {
            return members.stream().filter(Combatant::isAlive).findFirst().orElseThrow();
        }
    }

    private static class Combatant {
        private Pokemon pokemon;
        private final List<PokemonMove> moves;
        private int maxHp;
        private int hp;
        private int dynamaxTurns;
        private Pokemon dynamaxOriginalForm;
        private int dynamaxOriginalMaxHp;

        private Combatant(Pokemon pokemon, List<PokemonMove> moves) {
            this.pokemon = pokemon;
            this.moves = List.copyOf(moves);
            this.maxHp = (2 * pokemon.getBaseStat("hp") + 31) * LEVEL / 100 + LEVEL + 10;
            this.hp = maxHp;
        }

        private boolean isAlive() {
            return hp > 0;
        }
    }
}
