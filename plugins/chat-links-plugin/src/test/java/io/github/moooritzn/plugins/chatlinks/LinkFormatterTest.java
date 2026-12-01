package io.github.moooritzn.plugins.chatlinks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class LinkFormatterTest {

    private static final LinkFormatter FORMATTER = new LinkFormatter(
            List.of("de", "com", "dev"), "<aqua><underlined><link>", "<gray>Öffnen: <url>");

    /** Alle anklickbaren Stellen: Link-Text -> Ziel-URL. */
    private static Map<String, String> links(String message) {
        Map<String, String> result = new TreeMap<>();
        collect(FORMATTER.apply(Component.text(message)), result);
        return result;
    }

    private static void collect(Component component, Map<String, String> result) {
        ClickEvent<?> click = component.clickEvent();
        if (click != null) {
            result.put(PlainTextComponentSerializer.plainText().serialize(component), urlOf(click));
            return;
        }
        component.children().forEach(child -> collect(child, result));
    }

    private static String urlOf(ClickEvent<?> click) {
        assertEquals(ClickEvent.Action.OPEN_URL, click.action());
        return ((ClickEvent.Payload.Text) click.payload()).value();
    }

    private static String plain(String message) {
        return PlainTextComponentSerializer.plainText().serialize(FORMATTER.apply(Component.text(message)));
    }

    @Test
    void linksWithSchemeKeepTheirUrl() {
        assertEquals(Map.of("https://papermc.io/downloads", "https://papermc.io/downloads"),
                links("Schau mal https://papermc.io/downloads an"));
        assertEquals(Map.of("http://example.org", "http://example.org"), links("http://example.org"));
    }

    @Test
    void wwwLinksGetHttps() {
        assertEquals(Map.of("www.example.org/test?a=1", "https://www.example.org/test?a=1"),
                links("geh auf www.example.org/test?a=1"));
    }

    @Test
    void bareDomainsWithKnownEndingGetHttps() {
        assertEquals(Map.of("youtube.com/watch?v=abc", "https://youtube.com/watch?v=abc"),
                links("youtube.com/watch?v=abc"));
        assertEquals(Map.of("example.de", "https://example.de"), links("Unsere Seite: example.de"));
        assertEquals(Map.of("tools.example.dev", "https://tools.example.dev"), links("tools.example.dev"));
    }

    @Test
    void wordsWithDotsAreNotLinked() {
        assertEquals(Map.of(), links("z.B. hallo.du und test.unbekannt"));
        assertEquals(Map.of(), links("Version 1.21.11 ist da"));
        assertEquals(Map.of(), links("example.deutsch"));
    }

    @Test
    void emailAddressesAreNotLinked() {
        assertEquals(Map.of(), links("Schreib an info@example.de"));
    }

    @Test
    void trailingPunctuationIsNotPartOfTheLink() {
        assertEquals(Map.of("example.de", "https://example.de"), links("Kennst du example.de?"));
        assertEquals(Map.of("https://example.com/a", "https://example.com/a"), links("(siehe https://example.com/a)."));
        assertEquals("Kennst du example.de?", plain("Kennst du example.de?"));
    }

    @Test
    void balancedParenthesesStayInTheLink() {
        assertEquals(Map.of("https://de.wikipedia.org/wiki/Foo_(Bar)", "https://de.wikipedia.org/wiki/Foo_(Bar)"),
                links("https://de.wikipedia.org/wiki/Foo_(Bar)"));
    }

    @Test
    void multipleLinksInOneMessage() {
        assertEquals(Map.of("example.de", "https://example.de", "www.example.com", "https://www.example.com"),
                links("example.de oder www.example.com"));
    }

    @Test
    void messageTextIsUnchanged() {
        String message = "Hallo, schaut auf example.de vorbei!";
        assertEquals(message, plain(message));
    }

    @Test
    void linksHaveHoverText() {
        List<Component> withHover = new ArrayList<>();
        collectHover(FORMATTER.apply(Component.text("example.de")), withHover);
        assertNotNull(withHover.isEmpty() ? null : withHover.getFirst().hoverEvent());
    }

    private static void collectHover(Component component, List<Component> result) {
        if (component.hoverEvent() != null) {
            result.add(component);
        }
        component.children().forEach(child -> collectHover(child, result));
    }

    @Test
    void invalidDomainEndingsAreIgnored() {
        assertEquals(false, LinkFormatter.isValidDomainEnding("d e"));
        assertEquals(true, LinkFormatter.isValidDomainEnding("de"));
        // ungültige Endung darf das Muster nicht kaputt machen
        new LinkFormatter(List.of("de", "(.*)"), "<link>", "").pattern();
    }
}
