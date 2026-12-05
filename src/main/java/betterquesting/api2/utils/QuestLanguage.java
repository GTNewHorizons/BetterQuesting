package betterquesting.api2.utils;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StringTranslate;

import betterquesting.api.storage.BQ_Settings;
import betterquesting.core.BetterQuesting;

public final class QuestLanguage implements IResourceManagerReloadListener {

    public static final QuestLanguage INSTANCE = new QuestLanguage();

    private static final String ENGLISH = "en_US";
    private static final String[] QUEST_DOMAINS = { "betterquesting", "bq_standard", "questbook", "cb4bq" };
    private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-zA-Z0-9_-]+");

    private IResourceManager resources;
    private String loadedLanguage;
    private Map<String, String> translations;

    private QuestLanguage() {}

    @Override
    public synchronized void onResourceManagerReload(IResourceManager resourceManager) {
        resources = resourceManager;
        loadedLanguage = null;
        translations = null;
    }

    synchronized Map<String, String> getOverrides() {
        String language = BQ_Settings.questLanguage;
        if (resources == null || language.isEmpty()) {
            return null;
        }
        if (!language.equals(loadedLanguage)) {
            if (!LANGUAGE_CODE.matcher(language)
                .matches()) return null;
            Map<String, String> loaded = new HashMap<>();
            loadLanguage(loaded, ENGLISH);
            if (!ENGLISH.equals(language)) {
                loadLanguage(loaded, language);
            }
            translations = loaded;
            loadedLanguage = language;
        }
        return translations;
    }

    public static boolean hasTranslations(IResourceManager resources, String language) {
        if (!LANGUAGE_CODE.matcher(language)
            .matches()) return false;
        for (String domain : QUEST_DOMAINS) {
            try (InputStream stream = resources.getResource(langFile(domain, language))
                .getInputStream()) {
                return stream != null;
            } catch (IOException ignored) {}
        }
        return false;
    }

    private void loadLanguage(Map<String, String> target, String language) {
        Map<String, String> vanilla = new HashMap<>();
        readResources(vanilla, langFile("minecraft", language));
        vanilla.forEach((key, value) -> {
            if (key.startsWith("gui.") || key.startsWith("options.")
                || key.equals("container.inventory")
                || key.equals("advMode.command")) {
                target.put(key, value);
            }
        });
        for (String domain : QUEST_DOMAINS) {
            readResources(target, langFile(domain, language));
        }
    }

    private void readResources(Map<String, String> target, ResourceLocation file) {
        try {
            for (IResource resource : resources.getAllResources(file)) {
                try (InputStream stream = resource.getInputStream()) {
                    target.putAll(StringTranslate.parseLangFile(stream));
                }
            }
        } catch (FileNotFoundException ignored) {} catch (IOException e) {
            BetterQuesting.logger.warn("Could not load quest language resource {}", file, e);
        }
    }

    private static ResourceLocation langFile(String domain, String language) {
        return new ResourceLocation(domain, "lang/" + language + ".lang");
    }
}
