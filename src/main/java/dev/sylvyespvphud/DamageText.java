package dev.sylvyespvphud;
import java.util.Locale;
final class DamageText {
    static String error(String text, boolean hit) {
        if (text == null || text.isBlank()) return "Enter a message.";
        String rest = text.replace("{blocks}", "");
        if (hit) rest = rest.replace("{damage}", "");
        return rest.contains("{") || rest.contains("}") ? "Supported variables: {blocks}" + (hit ? ", {damage}" : "") : "";
    }
    static String number(double value,boolean estimated){return (estimated?"~":"")+String.format(Locale.ROOT,"%.1f",value);}
    static String format(String text,double blocks,double damage,boolean estimated) {
        String formatted=text.replace("{blocks}",number(blocks,false)).replace("{damage}",number(damage,estimated));
        return estimated&&!text.contains("{damage}")?formatted+" (estimated)":formatted;
    }
    static String format(String text, double blocks, double damage) {
        return text.replace("{blocks}", String.format(Locale.ROOT, "%.1f", blocks))
                .replace("{damage}", String.format(Locale.ROOT, "%.1f", damage));
    }
}
