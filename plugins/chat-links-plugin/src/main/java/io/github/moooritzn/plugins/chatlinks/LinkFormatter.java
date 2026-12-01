package io.github.moooritzn.plugins.chatlinks;

import io.github.moooritzn.mclib.text.Text;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

/**
 * Findet Links in einer Chat-Nachricht und macht sie anklickbar.
 *
 * <p>Erkannt werden Links mit {@code http(s)://}, Links mit {@code www.} sowie Domains ohne beides, sofern sie auf
 * eine der konfigurierten Endungen enden (z.B. {@code example.de}). Satzzeichen direkt hinter dem Link
 * ({@code .,!?} usw.) gehören nicht zum Link. E-Mail-Adressen werden nicht verlinkt. Unveränderlich und damit
 * thread-sicher (der Chat läuft asynchron).
 */
final class LinkFormatter {

    /** Zeichen, die am Ende eines Treffers als Satzzeichen gelten und nicht zum Link gehören. */
    private static final String TRAILING_PUNCTUATION = ".,!?;:'\")]}>";
    private static final Pattern VALID_TLD = Pattern.compile("[a-z0-9-]+");
    private static final Pattern HAS_SCHEME = Pattern.compile("(?i)^https?://");

    private final Pattern pattern;
    private final TextReplacementConfig replacement;
    private final String linkFormat;
    private final String hoverText;

    /**
     * @param domainEndings Endungen, die auch ohne {@code https://} und {@code www.} als Link gelten
     * @param linkFormat    MiniMessage-Format des Links, {@code <link>} = Link-Text
     * @param hoverText     MiniMessage-Hover-Text, {@code <url>} = Zieladresse; leer = kein Hover-Text
     */
    LinkFormatter(Collection<String> domainEndings, String linkFormat, String hoverText) {
        this.pattern = buildPattern(domainEndings);
        this.linkFormat = linkFormat;
        this.hoverText = hoverText;
        this.replacement = TextReplacementConfig.builder()
                .match(pattern)
                .replacement((match, builder) -> link(match.group()))
                .build();
    }

    /** Ob die Domain-Endung gültig ist (nur Buchstaben, Ziffern und Bindestrich). */
    static boolean isValidDomainEnding(String ending) {
        return VALID_TLD.matcher(ending).matches();
    }

    static Pattern buildPattern(Collection<String> domainEndings) {
        // Pfad, Query, Anker oder Port hinter der Domain
        String path = "(?:[/?#:][^\\s<>\"]*)?";
        String withScheme = "https?://[^\\s<>\"]+";
        String withWww = "www\\.[a-z0-9-]+(?:\\.[a-z0-9-]+)+" + path;
        String label = "[a-z0-9](?:[a-z0-9-]*[a-z0-9])?";
        String endings = domainEndings.stream()
                .map(ending -> ending.toLowerCase(Locale.ROOT))
                .filter(LinkFormatter::isValidDomainEnding)
                .distinct()
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        String bareDomain = endings.isEmpty() ? null
                : "(?:" + label + "\\.)+(?:" + endings + ")(?![a-z0-9-])" + path;
        // Nicht mitten in einem Wort, einer Adresse oder einer E-Mail (z.B. info@example.de) beginnen
        String start = "(?<![\\w@.\\-/])";
        String alternatives = withScheme + "|" + withWww + (bareDomain == null ? "" : "|" + bareDomain);
        return Pattern.compile(start + "(?:" + alternatives + ")", Pattern.CASE_INSENSITIVE);
    }

    /** Die Nachricht mit anklickbaren Links. */
    Component apply(Component message) {
        return message.replaceText(replacement);
    }

    Pattern pattern() {
        return pattern;
    }

    /** Baut den anklickbaren Link; abschließende Satzzeichen bleiben normaler Text dahinter. */
    private Component link(String match) {
        int end = linkEnd(match);
        String text = match.substring(0, end);
        String trailing = match.substring(end);
        if (text.isEmpty()) {
            return Component.text(match);
        }
        String url = HAS_SCHEME.matcher(text).find() ? text : "https://" + text;

        Component link = Text.mm(linkFormat, Placeholder.unparsed("link", text)).clickEvent(ClickEvent.openUrl(url));
        if (!hoverText.isBlank()) {
            link = link.hoverEvent(HoverEvent.showText(Text.mm(hoverText, Placeholder.unparsed("url", url))));
        }
        return trailing.isEmpty() ? link : Component.text().append(link).append(Component.text(trailing)).build();
    }

    /**
     * Ende des eigentlichen Links: Satzzeichen am Ende werden abgeschnitten – eine schließende Klammer aber nur,
     * wenn sie keine öffnende im Link hat (z.B. bleibt {@code wiki/Foo_(Bar)} vollständig).
     */
    static int linkEnd(String match) {
        int end = match.length();
        while (end > 0 && TRAILING_PUNCTUATION.indexOf(match.charAt(end - 1)) >= 0) {
            char last = match.charAt(end - 1);
            if (last == ')' && count(match, '(', end) >= count(match, ')', end)) {
                break;
            }
            end--;
        }
        return end;
    }

    private static int count(String text, char c, int end) {
        int count = 0;
        for (int i = 0; i < end; i++) {
            if (text.charAt(i) == c) {
                count++;
            }
        }
        return count;
    }
}
