package com.drina.web;

import com.drina.model.DrinaInfo;
import com.drina.model.Owner;
import com.drina.security.PasswordHasher;
import com.drina.server.OwnerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.regex.Pattern;

/**
 * Registre du site web : une sous-classe de {@link OwnerRepository} (le serveur d'origine, la passerelle TCP
 * et le publisher JMS l'utilisent donc sans rien changer) qui ajoute l'inscription, la creation / modification /
 * suppression de drinas et la sauvegarde sur disque (data/registry.json).
 *
 * Au premier demarrage, les donnees de demonstration sont lues dans owners.csv et drinas.csv (comme avant).
 */
public class WebRegistry extends OwnerRepository {

    public static final int MAX_DRINAS_PAR_PROPRIETAIRE = 20;
    public static final Set<String> MATERIAUX = Set.of("Palmes", "Bois", "Metal", "Filet");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$");
    private static final Pattern COULEUR = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private final Map<Integer, Compte> comptes = new ConcurrentHashMap<>();
    private final Map<String, Compte> parEmail = new ConcurrentHashMap<>();
    private final Map<Integer, DrinaWeb> drinas = new ConcurrentSkipListMap<>();

    private final Object verrou = new Object();
    private final ObjectMapper mapper = new ObjectMapper();
    private Path fichier;
    private int prochainOwnerId = 1;
    private int prochainDrinaId = 1;

    // ------------------------------------------------------------------ chargement

    /** Dossier de donnees : -Ddrina.data=... (par defaut ./data). */
    public static Path dossierDonnees() {
        return Path.of(System.getProperty("drina.data", "data"));
    }

    public static WebRegistry chargerParDefaut() throws IOException {
        return charger(dossierDonnees());
    }

    public static WebRegistry charger(Path dossier) throws IOException {
        WebRegistry repo = new WebRegistry();
        Files.createDirectories(dossier);
        repo.fichier = dossier.resolve("registry.json");
        if (Files.exists(repo.fichier)) {
            repo.lireFichier();
            System.out.println("[Registre web] " + repo.comptes.size() + " compte(s) et " + repo.drinas.size()
                    + " drina(s) charges depuis " + repo.fichier);
        } else {
            repo.chargerCsv();
            repo.sauvegarder();
            System.out.println("[Registre web] donnees de demonstration creees dans " + repo.fichier);
        }
        return repo;
    }

    /** Registre en memoire seulement (tests). */
    public static WebRegistry enMemoire() {
        return new WebRegistry();
    }

    private static List<String> lireLignes(String ressource) throws IOException {
        InputStream in = WebRegistry.class.getResourceAsStream(ressource);
        if (in == null) {
            throw new FileNotFoundException("Ressource introuvable : " + ressource);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> lignes = new ArrayList<>();
            String ligne;
            while ((ligne = reader.readLine()) != null) {
                ligne = ligne.trim();
                if (!ligne.isEmpty() && !ligne.startsWith("#")) {
                    lignes.add(ligne);
                }
            }
            return lignes;
        }
    }

    /** Donnees de demonstration : memes fichiers owners.csv / drinas.csv que le projet d'origine. */
    private void chargerCsv() throws IOException {
        for (String ligne : lireLignes("/owners.csv")) {
            String[] p = ligne.split(";");
            if (p.length != 3) {
                throw new IllegalArgumentException("owners.csv : ligne invalide : " + ligne);
            }
            String email = p[0].trim().toLowerCase(Locale.ROOT);
            Compte c = Compte.creer(prochainOwnerId++, p[1].trim(), email, p[2].trim());
            comptes.put(c.getId(), c);
            parEmail.put(email, c);
        }
        for (String ligne : lireLignes("/drinas.csv")) {
            String[] p = ligne.split(";");
            if (p.length != 5) {
                throw new IllegalArgumentException("drinas.csv : ligne invalide : " + ligne);
            }
            Compte c = parEmail.get(p[1].trim().toLowerCase(Locale.ROOT));
            if (c == null) {
                throw new IllegalArgumentException("drinas.csv : proprietaire inconnu : " + p[1]);
            }
            int id = Integer.parseInt(p[0].trim());
            if (drinas.containsKey(id)) {
                throw new IllegalArgumentException("drinas.csv : id de drina en double : " + id);
            }
            DrinaInfo info = new DrinaInfo(id, c.getId(), p[2].trim(),
                    Double.parseDouble(p[3].trim()), Double.parseDouble(p[4].trim()));
            drinas.put(id, new DrinaWeb(info, "", DrinaWeb.COULEUR_PAR_DEFAUT, DrinaWeb.MATERIAU_PAR_DEFAUT,
                    true, System.currentTimeMillis()));
            prochainDrinaId = Math.max(prochainDrinaId, id + 1);
        }
    }

    // ------------------------------------------------------------------ persistance (JSON)

    private void lireFichier() throws IOException {
        JsonNode racine = mapper.readTree(fichier.toFile());
        prochainOwnerId = racine.path("prochainOwnerId").asInt(1);
        prochainDrinaId = racine.path("prochainDrinaId").asInt(1);
        for (JsonNode o : racine.path("proprietaires")) {
            Compte c = Compte.restaurer(o.path("id").asInt(), o.path("nom").asText(), o.path("email").asText(),
                    o.path("sel").asText(), o.path("hash").asText(), o.path("creeLe").asLong());
            comptes.put(c.getId(), c);
            parEmail.put(c.getEmail(), c);
            prochainOwnerId = Math.max(prochainOwnerId, c.getId() + 1);
        }
        for (JsonNode d : racine.path("drinas")) {
            DrinaInfo info = new DrinaInfo(d.path("id").asInt(), d.path("ownerId").asInt(), d.path("nom").asText(),
                    d.path("latitude").asDouble(), d.path("longitude").asDouble());
            DrinaWeb dw = new DrinaWeb(info, d.path("description").asText(""),
                    d.path("couleur").asText(DrinaWeb.COULEUR_PAR_DEFAUT),
                    d.path("materiau").asText(DrinaWeb.MATERIAU_PAR_DEFAUT),
                    d.path("simulee").asBoolean(false), d.path("creeLe").asLong(),
                    d.path("seuil").asInt(DrinaWeb.SEUIL_PAR_DEFAUT),
                    d.path("recuperationLe").asLong(d.path("creeLe").asLong()), d.path("alerteLe").asLong(0));
            drinas.put(info.getId(), dw);
            prochainDrinaId = Math.max(prochainDrinaId, info.getId() + 1);
        }
    }

    /** Fichier temporaire puis renommage : jamais de fichier a moitie ecrit. A appeler sous verrou. */
    private void sauvegarder() {
        if (fichier == null) {
            return;
        }
        try {
            ObjectNode racine = mapper.createObjectNode();
            racine.put("prochainOwnerId", prochainOwnerId);
            racine.put("prochainDrinaId", prochainDrinaId);
            ArrayNode owners = racine.putArray("proprietaires");
            for (Compte c : comptes.values()) {
                ObjectNode n = owners.addObject();
                n.put("id", c.getId());
                n.put("nom", c.getNom());
                n.put("email", c.getEmail());
                n.put("sel", c.selBase64());
                n.put("hash", c.hashBase64());
                n.put("creeLe", c.getCreeLe());
            }
            ArrayNode liste = racine.putArray("drinas");
            for (DrinaWeb d : drinas.values()) {
                ObjectNode n = liste.addObject();
                n.put("id", d.getId());
                n.put("ownerId", d.getOwnerId());
                n.put("nom", d.getNom());
                n.put("latitude", d.getLatitude());
                n.put("longitude", d.getLongitude());
                n.put("description", d.getDescription());
                n.put("couleur", d.getCouleur());
                n.put("materiau", d.getMateriau());
                n.put("simulee", d.isSimulee());
                n.put("creeLe", d.getCreeLe());
                n.put("seuil", d.getSeuil());
                n.put("recuperationLe", d.getRecuperationLe());
                n.put("alerteLe", d.getAlerteLe());
            }
            Path temporaire = fichier.resolveSibling(fichier.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporaire.toFile(), racine);
            try {
                Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[Registre web] sauvegarde impossible : " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ OwnerRepository : methodes d'origine, redefinies

    /** Meme contrat que l'original : le proprietaire si email + mot de passe sont corrects, sinon null. */
    @Override
    public Owner authentifier(String email, String motDePasse) {
        Compte c = connecter(email, motDePasse);
        return c == null ? null : c.owner();
    }

    @Override
    public DrinaInfo drina(int drinaId) {
        DrinaWeb d = drinas.get(drinaId);
        return d == null ? null : d.info();
    }

    @Override
    public Owner proprietaireDe(int drinaId) {
        DrinaWeb d = drinas.get(drinaId);
        Compte c = d == null ? null : comptes.get(d.getOwnerId());
        return c == null ? null : c.owner();
    }

    @Override
    public List<DrinaInfo> drinasDe(int ownerId) {
        List<DrinaInfo> resultat = new ArrayList<>();
        for (DrinaWeb d : drinas.values()) {
            if (d.getOwnerId() == ownerId) {
                resultat.add(d.info());
            }
        }
        return resultat;
    }

    // ------------------------------------------------------------------ comptes

    public Compte connecter(String email, String motDePasse) {
        Compte c = parEmail.get(email.trim().toLowerCase(Locale.ROOT));
        if (c == null) {
            // meme duree de calcul que pour un vrai compte : ne revele pas si l'email existe
            PasswordHasher.hacher(motDePasse.toCharArray(), new byte[16]);
            return null;
        }
        return c.verifier(motDePasse) ? c : null;
    }

    public Compte inscrire(String nom, String email, String motDePasse) {
        nom = nettoyer(nom);
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (nom.length() < 2 || nom.length() > 60) {
            throw new RegistryException(400, "Le nom doit contenir entre 2 et 60 caracteres.");
        }
        if (email.length() > 120 || !EMAIL.matcher(email).matches()) {
            throw new RegistryException(400, "Adresse email invalide.");
        }
        validerMotDePasse(motDePasse);
        if (parEmail.containsKey(email)) {
            throw new RegistryException(409, "Un compte existe deja avec cette adresse email.");
        }
        Compte brouillon = Compte.creer(0, nom, email, motDePasse); // hachage PBKDF2 (lent) hors verrou
        synchronized (verrou) {
            if (parEmail.containsKey(email)) {
                throw new RegistryException(409, "Un compte existe deja avec cette adresse email.");
            }
            Compte nouveau = Compte.restaurer(prochainOwnerId++, nom, email, brouillon.selBase64(),
                    brouillon.hashBase64(), brouillon.getCreeLe());
            comptes.put(nouveau.getId(), nouveau);
            parEmail.put(email, nouveau);
            sauvegarder();
            return nouveau;
        }
    }

    public Compte modifierNom(int ownerId, String nom) {
        nom = nettoyer(nom);
        if (nom.length() < 2 || nom.length() > 60) {
            throw new RegistryException(400, "Le nom doit contenir entre 2 et 60 caracteres.");
        }
        synchronized (verrou) {
            Compte actuel = compte(ownerId);
            if (actuel == null) {
                throw new RegistryException(404, "Compte introuvable.");
            }
            Compte modifie = actuel.avecNom(nom);
            remplacer(modifie);
            return modifie;
        }
    }

    public void changerMotDePasse(int ownerId, String ancien, String nouveau) {
        validerMotDePasse(nouveau);
        Compte actuel = compte(ownerId);
        if (actuel == null) {
            throw new RegistryException(404, "Compte introuvable.");
        }
        if (!actuel.verifier(ancien == null ? "" : ancien)) {
            throw new RegistryException(403, "Mot de passe actuel incorrect.");
        }
        Compte modifie = actuel.avecMotDePasse(nouveau);
        synchronized (verrou) {
            remplacer(modifie);
        }
    }

    private void remplacer(Compte modifie) {
        comptes.put(modifie.getId(), modifie);
        parEmail.put(modifie.getEmail(), modifie);
        sauvegarder();
    }

    private static void validerMotDePasse(String motDePasse) {
        if (motDePasse == null || motDePasse.length() < 6) {
            throw new RegistryException(400, "Le mot de passe doit contenir au moins 6 caracteres.");
        }
        if (motDePasse.length() > 100) {
            throw new RegistryException(400, "Le mot de passe est trop long (100 caracteres maximum).");
        }
    }

    public Compte compte(int ownerId) {
        return comptes.get(ownerId);
    }

    // ------------------------------------------------------------------ drinas

    public DrinaWeb creerDrina(int ownerId, String nom, String description, double latitude, double longitude,
                               String couleur, String materiau, boolean simulee, int seuil) {
        validerDrina(nom, description, latitude, longitude, couleur, materiau);
        validerSeuil(seuil);
        synchronized (verrou) {
            if (!comptes.containsKey(ownerId)) {
                throw new RegistryException(404, "Compte introuvable.");
            }
            if (drinasWebDe(ownerId).size() >= MAX_DRINAS_PAR_PROPRIETAIRE) {
                throw new RegistryException(400, "Limite atteinte : " + MAX_DRINAS_PAR_PROPRIETAIRE + " drinas par compte.");
            }
            int id = prochainDrinaId++;
            DrinaWeb d = new DrinaWeb(new DrinaInfo(id, ownerId, nettoyer(nom), latitude, longitude),
                    nettoyer(description), couleur.toLowerCase(Locale.ROOT), materiau, simulee, System.currentTimeMillis(),
                    seuil, System.currentTimeMillis(), 0);
            drinas.put(id, d);
            sauvegarder();
            return d;
        }
    }

    public DrinaWeb modifierDrina(int drinaId, String nom, String description, double latitude, double longitude,
                                  String couleur, String materiau, int seuil) {
        validerDrina(nom, description, latitude, longitude, couleur, materiau);
        validerSeuil(seuil);
        synchronized (verrou) {
            DrinaWeb actuelle = drinas.get(drinaId);
            if (actuelle == null) {
                throw new RegistryException(404, "Drina introuvable.");
            }
            DrinaWeb modifiee = actuelle.avecDetails(nettoyer(nom), nettoyer(description), latitude, longitude,
                    couleur.toLowerCase(Locale.ROOT), materiau).avecSeuil(seuil);
            drinas.put(drinaId, modifiee);
            sauvegarder();
            return modifiee;
        }
    }

    public DrinaWeb definirSimulation(int drinaId, boolean simulee) {
        synchronized (verrou) {
            DrinaWeb actuelle = drinas.get(drinaId);
            if (actuelle == null) {
                throw new RegistryException(404, "Drina introuvable.");
            }
            DrinaWeb modifiee = actuelle.avecSimulee(simulee);
            drinas.put(drinaId, modifiee);
            sauvegarder();
            return modifiee;
        }
    }

    /** La drina est prete a recuperer : l'alerte est enregistree (et survit a un redemarrage). */
    public DrinaWeb marquerAlerte(int drinaId, long instant) {
        synchronized (verrou) {
            DrinaWeb actuelle = drinas.get(drinaId);
            if (actuelle == null) {
                return null;
            }
            DrinaWeb m = actuelle.avecAlerte(instant);
            drinas.put(drinaId, m);
            sauvegarder();
            return m;
        }
    }

    /** Le proprietaire a recupere sa drina : le compteur de poissons repart de zero. */
    public DrinaWeb recuperer(int drinaId, long instant) {
        synchronized (verrou) {
            DrinaWeb actuelle = drinas.get(drinaId);
            if (actuelle == null) {
                throw new RegistryException(404, "Drina introuvable.");
            }
            DrinaWeb m = actuelle.avecRecuperation(instant);
            drinas.put(drinaId, m);
            sauvegarder();
            return m;
        }
    }

    private static void validerSeuil(int seuil) {
        if (seuil < 1 || seuil > 500) {
            throw new RegistryException(400, "Le seuil d'alerte doit etre compris entre 1 et 500 poissons.");
        }
    }

    public void supprimerDrina(int drinaId) {
        synchronized (verrou) {
            if (drinas.remove(drinaId) != null) {
                sauvegarder();
            }
        }
    }

    private static void validerDrina(String nom, String description, double latitude, double longitude,
                                     String couleur, String materiau) {
        String n = nettoyer(nom);
        if (n.length() < 2 || n.length() > 60) {
            throw new RegistryException(400, "Le nom de la drina doit contenir entre 2 et 60 caracteres.");
        }
        if (nettoyer(description).length() > 300) {
            throw new RegistryException(400, "La description est trop longue (300 caracteres maximum).");
        }
        if (Double.isNaN(latitude) || latitude < -90 || latitude > 90
                || Double.isNaN(longitude) || longitude < -180 || longitude > 180) {
            throw new RegistryException(400, "Coordonnees GPS invalides.");
        }
        if (couleur == null || !COULEUR.matcher(couleur).matches()) {
            throw new RegistryException(400, "Couleur invalide.");
        }
        if (materiau == null || !MATERIAUX.contains(materiau)) {
            throw new RegistryException(400, "Materiau invalide.");
        }
    }

    private static String nettoyer(String texte) {
        return texte == null ? "" : texte.replaceAll("\\p{Cntrl}", " ").trim();
    }

    /** Distance GPS (Haversine) en metres. */
    static double distanceMetres(double lat1, double lon1, double lat2, double lon2) {
        double rayonTerre = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * rayonTerre * Math.asin(Math.sqrt(a));
    }

    /** Distance en metres jusqu'a la drina la plus proche de ce proprietaire (hors 'sauf'). */
    public double distanceDrinaProcheMetres(int ownerId, int sauf, double lat, double lon) {
        double min = Double.MAX_VALUE;
        for (DrinaWeb d : drinasWebDe(ownerId)) {
            if (d.getId() != sauf) {
                min = Math.min(min, distanceMetres(lat, lon, d.getLatitude(), d.getLongitude()));
            }
        }
        return min;
    }

    // ------------------------------------------------------------------ lecture (vue web)

    public DrinaWeb drinaWeb(int drinaId) {
        return drinas.get(drinaId);
    }

    public List<DrinaWeb> drinasWebDe(int ownerId) {
        List<DrinaWeb> resultat = new ArrayList<>();
        for (DrinaWeb d : drinas.values()) {
            if (d.getOwnerId() == ownerId) {
                resultat.add(d);
            }
        }
        return resultat;
    }

    public Collection<DrinaWeb> toutesLesDrinasWeb() {
        return new ArrayList<>(drinas.values());
    }

    public int nombreProprietaires() {
        return comptes.size();
    }
}
