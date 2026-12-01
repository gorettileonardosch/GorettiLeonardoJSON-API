package gorettileonardojson.api;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;

@SuppressWarnings("serial")
public class PokeShowdownWindow extends JFrame {

    private static final int TEAM_SIZE = 6;
    private static final int LEVEL = 50;
    private static final int MAX_TURNS = 100;
    private static final Color BACKGROUND = new Color(20, 25, 38);
    private static final Color PANEL = new Color(34, 42, 59);
    private static final Color ACCENT = new Color(255, 190, 64);
    private static final Color TEXT = new Color(239, 242, 248);
    private static final Color MUTED = new Color(174, 184, 203);

    private final PokeApiPokemonSource source;
    private final Random random = new Random();
    private final ConcurrentHashMap<String, ImageIcon> spriteCache = new ConcurrentHashMap<>();
    private final Set<String> loadingSprites = ConcurrentHashMap.newKeySet();
    private final PokemonCard playerCard = new PokemonCard();
    private final PokemonCard botCard = new PokemonCard();
    private final JPanel movePanel = new JPanel(new GridLayout(2, 2, 8, 8));
    private final JPanel benchPanel = new JPanel(new GridLayout(1, TEAM_SIZE, 8, 8));
    private final JTextArea battleLog = new JTextArea();
    private final JLabel statusLabel = new JLabel("Premi «Nuova partita» per iniziare.");
    private final JButton newGameButton = new JButton("Nuova partita");
    private final JButton[] moveButtons = new JButton[4];
    private final JButton[] benchButtons = new JButton[TEAM_SIZE];
    private final JComboBox<String> specialAction = new JComboBox<>(
            new String[]{"Nessuna", "Dynamax", "Mossa Z", "Mega", "Gigamax"});

    private List<Fighter> playerTeam = List.of();
    private List<Fighter> botTeam = List.of();
    private int playerActive;
    private int botActive;
    private int turn;
    private boolean actionInProgress;
    private boolean gameOver = true;
    private boolean dynamaxUsed;
    private boolean zMoveUsed;
    private boolean zMovePending;
    private boolean megaUsed;

    public PokeShowdownWindow(PokeApiPokemonSource source) {
        super("Poke Showdown");
        this.source = source;
        buildInterface();
        startNewGame();
    }

    private void buildInterface() {
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(900, 700));
        setSize(1100, 850);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BACKGROUND);
        root.setBorder(new EmptyBorder(16, 18, 16, 18));
        setContentPane(root);

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        JLabel title = new JLabel("POKE SHOWDOWN");
        title.setForeground(ACCENT);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 25));
        statusLabel.setForeground(MUTED);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        JPanel headings = new JPanel();
        headings.setOpaque(false);
        headings.setLayout(new BoxLayout(headings, BoxLayout.Y_AXIS));
        headings.add(title);
        headings.add(Box.createVerticalStrut(5));
        headings.add(statusLabel);
        styleButton(newGameButton, ACCENT, BACKGROUND);
        newGameButton.addActionListener(event -> startNewGame());
        header.add(headings, BorderLayout.CENTER);
        header.add(newGameButton, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        JPanel arena = new JPanel();
        arena.setOpaque(false);
        arena.setLayout(new BoxLayout(arena, BoxLayout.Y_AXIS));
        arena.add(createSide("SQUADRA BOT", botCard));
        arena.add(Box.createVerticalStrut(9));
        battleLog.setEditable(false);
        battleLog.setLineWrap(true);
        battleLog.setWrapStyleWord(true);
        battleLog.setBackground(new Color(14, 18, 28));
        battleLog.setForeground(TEXT);
        battleLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        battleLog.setBorder(new EmptyBorder(9, 10, 9, 10));
        JScrollPane logScroll = new JScrollPane(battleLog);
        logScroll.setBorder(BorderFactory.createLineBorder(new Color(52, 62, 82)));
        logScroll.setPreferredSize(new Dimension(800, 150));
        logScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 170));
        arena.add(logScroll);
        arena.add(Box.createVerticalStrut(9));
        arena.add(createSide("LA TUA SQUADRA", playerCard));
        root.add(arena, BorderLayout.CENTER);

        JPanel controls = new JPanel();
        controls.setOpaque(false);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        JLabel benchTitle = new JLabel("SQUADRA - clicca un Pokémon per cambiarlo");
        styleLabel(benchTitle, MUTED, 11, Font.BOLD);
        controls.add(benchTitle);
        controls.add(Box.createVerticalStrut(5));
        benchPanel.setOpaque(false);
        for (int i = 0; i < TEAM_SIZE; i++) {
            JButton button = new JButton("—");
            benchButtons[i] = button;
            styleButton(button, PANEL, TEXT);
            final int memberIndex = i;
            button.addActionListener(event -> switchPokemon(memberIndex));
            benchPanel.add(button);
        }
        controls.add(benchPanel);
        controls.add(Box.createVerticalStrut(9));

        JPanel actions = new JPanel(new BorderLayout(10, 0));
        actions.setOpaque(false);
        movePanel.setOpaque(false);
        for (int i = 0; i < moveButtons.length; i++) {
            JButton button = new JButton("Mossa " + (i + 1));
            moveButtons[i] = button;
            styleButton(button, PANEL, TEXT);
            final int moveIndex = i;
            button.addActionListener(event -> playMove(moveIndex));
            movePanel.add(button);
        }
        actions.add(movePanel, BorderLayout.CENTER);
        specialAction.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        specialAction.setToolTipText("Trasformazione da usare con la prossima mossa");
        actions.add(specialAction, BorderLayout.EAST);
        controls.add(actions);
        root.add(controls, BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                actionInProgress = true;
            }
        });
        refreshView();
    }

    private JPanel createSide(String title, PokemonCard card) {
        JPanel side = new JPanel(new BorderLayout(8, 0));
        side.setBackground(PANEL);
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(52, 62, 82)),
                new EmptyBorder(7, 10, 7, 10)));
        side.setMaximumSize(new Dimension(Integer.MAX_VALUE, 155));
        JLabel sideTitle = new JLabel(title);
        styleLabel(sideTitle, ACCENT, 11, Font.BOLD);
        side.add(sideTitle, BorderLayout.NORTH);
        side.add(card, BorderLayout.CENTER);
        return side;
    }

    private void startNewGame() {
        if (actionInProgress) {
            return;
        }
        actionInProgress = true;
        gameOver = true;
        playerTeam = List.of();
        botTeam = List.of();
        statusLabel.setText("Recupero squadre casuali da PokeAPI...");
        battleLog.setText("");
        refreshView();

        new SwingWorker<List<List<Pokemon>>, Void>() {
            @Override
            protected List<List<Pokemon>> doInBackground() throws Exception {
                return List.of(source.createRandomTeam(random), source.createRandomTeam(random));
            }

            @Override
            protected void done() {
                try {
                    List<List<Pokemon>> teams = get();
                    playerTeam = createTeam(teams.get(0));
                    botTeam = createTeam(teams.get(1));
                    playerActive = 0;
                    botActive = 0;
                    turn = 1;
                    dynamaxUsed = false;
                    zMoveUsed = false;
                    zMovePending = false;
                    megaUsed = false;
                    gameOver = false;
                    battleLog.setText("Le squadre sono pronte. Seleziona una mossa per iniziare.\n");
                    statusLabel.setText("Le mosse, le statistiche e gli sprite provengono da PokeAPI.");
                } catch (Exception exception) {
                    statusLabel.setText("Errore nel caricamento: " + errorMessage(exception));
                    battleLog.setText("Controlla la connessione e riprova con «Nuova partita».");
                } finally {
                    actionInProgress = false;
                    refreshView();
                }
            }
        }.execute();
    }

    private List<Fighter> createTeam(List<Pokemon> pokemon) {
        List<Fighter> team = new ArrayList<>();
        for (Pokemon member : pokemon) {
            List<PokemonMove> moves = new ArrayList<>(member.moves);
            Collections.shuffle(moves, random);
            team.add(new Fighter(member, moves.subList(0, Math.min(4, moves.size()))));
        }
        if (team.size() != TEAM_SIZE) {
            throw new IllegalStateException("PokeAPI non ha restituito sei Pokémon.");
        }
        return team;
    }

    private void playMove(int moveIndex) {
        if (!canAct() || moveIndex >= currentPlayer().moves.size()) {
            return;
        }
        String selectedSpecial = switch (specialAction.getSelectedIndex()) {
            case 1 -> "d";
            case 2 -> "z";
            case 3 -> "m";
            case 4 -> "g";
            default -> "n";
        };
        runPlayerTurn(moveIndex, selectedSpecial);
    }

    private void runPlayerTurn(int moveIndex, String special) {
        actionInProgress = true;
        refreshView();
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() throws Exception {
                Fighter player = currentPlayer();
                Fighter bot = currentBot();
                BattleMove playerMove = source.getMove(player.moves.get(moveIndex).move.name);
                BattleMove botMove = randomMove(bot);
                List<String> events = new ArrayList<>();
                transform(player, special, events);
                events.add(String.format("Turno %d: %s contro %s.", turn, player.pokemon.getDisplayName(),
                        bot.pokemon.getDisplayName()));
                if (battleStat(player.pokemon, "speed") >= battleStat(bot.pokemon, "speed")) {
                    attack(player, bot, playerMove, events);
                    if (bot.isAlive()) {
                        attack(bot, player, botMove, events);
                    }
                } else {
                    attack(bot, player, botMove, events);
                    if (player.isAlive()) {
                        attack(player, bot, playerMove, events);
                    }
                }
                zMovePending = false;
                return events;
            }

            @Override
            protected void done() {
                completeAction(this);
            }
        }.execute();
    }

    private void switchPokemon(int memberIndex) {
        if (!canAct() || memberIndex == playerActive
                || !playerTeam.get(memberIndex).isAlive()) {
            return;
        }
        playerActive = memberIndex;
        actionInProgress = true;
        refreshView();
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() throws Exception {
                List<String> events = new ArrayList<>();
                events.add("Hai mandato in campo " + currentPlayer().pokemon.getDisplayName() + ".");
                attack(currentBot(), currentPlayer(), randomMove(currentBot()), events);
                return events;
            }

            @Override
            protected void done() {
                completeAction(this);
            }
        }.execute();
    }

    private void completeAction(SwingWorker<List<String>, Void> worker) {
        try {
            for (String event : worker.get()) {
                appendLog(event);
            }
            turn++;
            advanceFainted();
            if (!hasAlive(playerTeam) || !hasAlive(botTeam)) {
                gameOver = true;
                statusLabel.setText(hasAlive(playerTeam) ? "Hai vinto!" : "Il bot ha vinto.");
            } else if (turn > MAX_TURNS) {
                gameOver = true;
                statusLabel.setText("Pareggio: limite di 100 turni raggiunto.");
            } else {
                statusLabel.setText("Turno " + turn + " - scegli una mossa o cambia Pokémon.");
            }
        } catch (Exception exception) {
            statusLabel.setText("Errore durante il turno: " + errorMessage(exception));
            appendLog("Il turno non è stato completato. Puoi riprovare.");
        } finally {
            actionInProgress = false;
            refreshView();
        }
    }

    private void transform(Fighter fighter, String special, List<String> events)
            throws IOException, InterruptedException {
        switch (special) {
            case "d" -> {
                if (dynamaxUsed) {
                    events.add("Dynamax è già stato usato.");
                } else {
                    dynamax(fighter);
                    events.add(fighter.pokemon.getDisplayName() + " si dynamaxizza!");
                }
            }
            case "z" -> {
                if (zMoveUsed) {
                    events.add("La Mossa Z è già stata usata.");
                } else {
                    zMoveUsed = true;
                    zMovePending = true;
                    events.add("La prossima mossa è potenziata come Mossa Z.");
                }
            }
            case "m", "g" -> {
                boolean gmax = special.equals("g");
                if ((gmax && dynamaxUsed) || (!gmax && megaUsed)) {
                    events.add(gmax ? "Dynamax/Gigamax è già stato usato."
                            : "Mega è già stata usata.");
                    return;
                }
                Pokemon form = source.findBattleForm(fighter.pokemon, gmax);
                if (form == null) {
                    events.add("Nessuna forma " + (gmax ? "Gigamax" : "Mega")
                            + " disponibile per " + fighter.pokemon.getDisplayName() + ".");
                    return;
                }
                int previousMaxHp = fighter.maxHp;
                int previousHp = fighter.hp;
                Pokemon previousForm = fighter.pokemon;
                fighter.pokemon = form;
                fighter.maxHp = calculateMaxHp(form);
                fighter.hp = Math.max(1, previousHp * fighter.maxHp / previousMaxHp);
                events.add(fighter.pokemon.getDisplayName() + " si trasforma!");
                if (gmax) {
                    fighter.dynamaxOriginalForm = previousForm;
                    fighter.dynamaxOriginalMaxHp = previousMaxHp;
                    dynamax(fighter);
                } else {
                    megaUsed = true;
                }
            }
            default -> {
            }
        }
    }

    private void dynamax(Fighter fighter) {
        dynamaxUsed = true;
        fighter.maxHp *= 2;
        fighter.hp *= 2;
        fighter.dynamaxTurns = 3;
    }

    private void attack(Fighter attacker, Fighter defender, BattleMove move, List<String> events)
            throws IOException, InterruptedException {
        int power = move.power;
        if (power <= 0 && move.damageClass != null && !"status".equals(move.damageClass.name)) {
            power = 60;
        }
        if (zMovePending && attacker == currentPlayer()) {
            power = zMovePower(power);
            zMoveUsed = true;
            zMovePending = false;
        }

        events.add(attacker.pokemon.getDisplayName() + " usa " + displayName(move.name) + ".");
        if (move.accuracy > 0 && random.nextInt(100) >= move.accuracy) {
            events.add("La mossa manca il bersaglio.");
        } else if (power <= 0 || move.damageClass == null
                || "status".equals(move.damageClass.name)) {
            int healPercent = move.meta == null ? 0 : move.meta.healing;
            if (healPercent > 0) {
                int healed = Math.max(1, attacker.maxHp * healPercent / 100);
                attacker.hp = Math.min(attacker.maxHp, attacker.hp + healed);
                events.add(attacker.pokemon.getDisplayName() + " recupera " + healed + " PS.");
            } else {
                events.add("Mossa di stato: effetto non simulato.");
            }
        } else {
            int damage = calculateDamage(attacker, defender, move, power);
            if (attacker.dynamaxTurns > 0) {
                damage = (int) Math.round(damage * 1.5);
            }
            defender.hp = Math.max(0, defender.hp - damage);
            events.add(damage == 0 ? "Non ha effetto." : "Infligge " + damage + " danni.");
            if (!defender.isAlive()) {
                events.add(defender.pokemon.getDisplayName() + " è esausto.");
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
            events.add(attacker.pokemon.getDisplayName() + " torna alla forma normale.");
        }
    }

    private int calculateDamage(Fighter attacker, Fighter defender, BattleMove move, int power)
            throws IOException, InterruptedException {
        boolean physical = move.damageClass.name.equals("physical");
        int attack = battleStat(attacker.pokemon, physical ? "attack" : "special-attack");
        int defense = battleStat(defender.pokemon, physical ? "defense" : "special-defense");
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

    private int battleStat(Pokemon pokemon, String stat) {
        return (2 * pokemon.getBaseStat(stat) + 31) * LEVEL / 100 + 5;
    }

    private int calculateMaxHp(Pokemon pokemon) {
        return (2 * pokemon.getBaseStat("hp") + 31) * LEVEL / 100 + LEVEL + 10;
    }

    private BattleMove randomMove(Fighter fighter) throws IOException, InterruptedException {
        PokemonMove move = fighter.moves.get(random.nextInt(fighter.moves.size()));
        return source.getMove(move.move.name);
    }

    private void advanceFainted() {
        playerActive = nextAlive(playerTeam, playerActive);
        botActive = nextAlive(botTeam, botActive);
    }

    private static int nextAlive(List<Fighter> team, int current) {
        if (team.isEmpty() || team.get(current).isAlive()) {
            return current;
        }
        for (int offset = 1; offset <= team.size(); offset++) {
            int index = (current + offset) % team.size();
            if (team.get(index).isAlive()) {
                return index;
            }
        }
        return current;
    }

    private boolean canAct() {
        return !actionInProgress && !gameOver && !playerTeam.isEmpty() && !botTeam.isEmpty();
    }

    private Fighter currentPlayer() {
        return playerTeam.get(playerActive);
    }

    private Fighter currentBot() {
        return botTeam.get(botActive);
    }

    private static boolean hasAlive(List<Fighter> team) {
        return team.stream().anyMatch(Fighter::isAlive);
    }

    private void refreshView() {
        if (playerTeam.isEmpty() || botTeam.isEmpty()) {
            playerCard.clear();
            botCard.clear();
            for (JButton button : moveButtons) {
                button.setEnabled(false);
            }
            for (JButton button : benchButtons) {
                button.setEnabled(false);
            }
            newGameButton.setEnabled(!actionInProgress);
            return;
        }

        advanceFainted();
        Fighter player = currentPlayer();
        Fighter bot = currentBot();
        playerCard.update(player.pokemon, player.hp, player.maxHp, false);
        botCard.update(bot.pokemon, bot.hp, bot.maxHp, true);

        for (int i = 0; i < moveButtons.length; i++) {
            if (i < player.moves.size()) {
                moveButtons[i].setText(displayName(player.moves.get(i).move.name));
                moveButtons[i].setEnabled(canAct());
            } else {
                moveButtons[i].setText("—");
                moveButtons[i].setEnabled(false);
            }
        }
        for (int i = 0; i < benchButtons.length; i++) {
            Fighter fighter = playerTeam.get(i);
            benchButtons[i].setText("<html><center>" + fighter.pokemon.getDisplayName()
                    + "<br>PS " + fighter.hp + "/" + fighter.maxHp + "</center></html>");
            benchButtons[i].setEnabled(canAct() && i != playerActive && fighter.isAlive());
        }
        newGameButton.setEnabled(!actionInProgress);
        specialAction.setEnabled(canAct());
    }

    private void appendLog(String event) {
        battleLog.append(event + "\n");
        battleLog.setCaretPosition(battleLog.getDocument().getLength());
    }

    private void loadSprite(JLabel target, String imageUrl) {
        target.putClientProperty("sprite-url", imageUrl);
        target.setIcon(null);
        target.setText("Caricamento sprite...");
        if (imageUrl == null || imageUrl.isBlank()) {
            target.setText("Sprite non disponibile");
            return;
        }
        ImageIcon cached = spriteCache.get(imageUrl);
        if (cached != null) {
            target.setText("");
            target.setIcon(cached);
            return;
        }
        if (!loadingSprites.add(imageUrl)) {
            return;
        }
        new SwingWorker<ImageIcon, Void>() {
            @Override
            protected ImageIcon doInBackground() throws Exception {
                URLConnection connection = URI.create(imageUrl).toURL().openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                BufferedImage image;
                try (InputStream response = connection.getInputStream()) {
                    image = ImageIO.read(response);
                }
                if (image == null) {
                    throw new IOException("Il server non ha restituito un'immagine valida.");
                }
                Image scaled = image.getScaledInstance(128, 128, Image.SCALE_SMOOTH);
                return new ImageIcon(scaled);
            }

            @Override
            protected void done() {
                loadingSprites.remove(imageUrl);
                if (!imageUrl.equals(target.getClientProperty("sprite-url"))) {
                    return;
                }
                try {
                    ImageIcon icon = get();
                    spriteCache.put(imageUrl, icon);
                    target.setText("");
                    target.setIcon(icon);
                } catch (Exception exception) {
                    target.setIcon(null);
                    target.setText("Sprite non caricato");
                    statusLabel.setText("Errore caricamento sprite: " + errorMessage(exception));
                }
            }
        }.execute();
    }

    private static String displayName(String name) {
        if (name == null || name.isBlank()) {
            return "Sconosciuta";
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

    private static String errorMessage(Exception exception) {
        Throwable cause = exception.getCause() == null ? exception : exception.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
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

    private static void styleLabel(JLabel label, Color color, int size, int style) {
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, style, size));
    }

    private static void styleButton(JButton button, Color background, Color foreground) {
        button.setBackground(background);
        button.setForeground(foreground);
        button.setFocusPainted(false);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(70, 81, 103)),
                new EmptyBorder(7, 9, 7, 9)));
    }

    private final class PokemonCard extends JPanel {

        private final JLabel sprite = new JLabel("", SwingConstants.CENTER);
        private final JLabel name = new JLabel("In attesa della squadra");
        private final JLabel types = new JLabel(" ");
        private final JProgressBar hp = new JProgressBar();
        private final JLabel hpText = new JLabel("PS —");

        private PokemonCard() {
            setOpaque(false);
            setLayout(new BorderLayout(10, 0));
            sprite.setPreferredSize(new Dimension(132, 132));
            add(sprite, BorderLayout.WEST);
            JPanel details = new JPanel();
            details.setOpaque(false);
            details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));
            styleLabel(name, TEXT, 20, Font.BOLD);
            styleLabel(types, MUTED, 13, Font.PLAIN);
            styleLabel(hpText, TEXT, 12, Font.BOLD);
            hp.setStringPainted(true);
            hp.setForeground(new Color(83, 201, 126));
            hp.setBackground(new Color(61, 70, 87));
            hp.setBorderPainted(false);
            hp.setString("");
            hp.setMaximumSize(new Dimension(Integer.MAX_VALUE, 14));
            details.add(Box.createVerticalGlue());
            details.add(name);
            details.add(Box.createVerticalStrut(5));
            details.add(types);
            details.add(Box.createVerticalStrut(9));
            details.add(hp);
            details.add(Box.createVerticalStrut(4));
            details.add(hpText);
            details.add(Box.createVerticalGlue());
            add(details, BorderLayout.CENTER);
        }

        private void update(Pokemon pokemon, int currentHp, int maxHp, boolean opponent) {
            name.setText(pokemon.getDisplayName());
            String typeNames = pokemon.types == null ? "" : pokemon.types.stream()
                    .filter(type -> type.type != null && type.type.name != null)
                    .map(type -> displayName(type.type.name))
                    .reduce((first, second) -> first + " / " + second)
                    .orElse("Tipo sconosciuto");
            types.setText(typeNames);
            hp.setMaximum(Math.max(1, maxHp));
            hp.setValue(Math.max(0, currentHp));
            hpText.setText("PS " + currentHp + " / " + maxHp);
            if (maxHp > 0 && currentHp * 100 / maxHp <= 25) {
                hp.setForeground(new Color(225, 75, 75));
            } else if (maxHp > 0 && currentHp * 100 / maxHp <= 50) {
                hp.setForeground(ACCENT);
            } else {
                hp.setForeground(new Color(83, 201, 126));
            }
            String imageUrl = null;
            if (pokemon.sprites != null) {
                imageUrl = opponent && pokemon.sprites.backDefault != null
                        ? pokemon.sprites.backDefault : pokemon.sprites.frontDefault;
            }
            loadSprite(sprite, imageUrl);
        }

        private void clear() {
            name.setText("In attesa della squadra");
            types.setText(" ");
            hp.setValue(0);
            hpText.setText("PS —");
            sprite.setIcon(null);
            sprite.setText("");
        }
    }

    private static final class Fighter {

        private Pokemon pokemon;
        private final List<PokemonMove> moves;
        private int hp;
        private int maxHp;
        private int dynamaxTurns;
        private Pokemon dynamaxOriginalForm;
        private int dynamaxOriginalMaxHp;

        private Fighter(Pokemon pokemon, List<PokemonMove> moves) {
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
