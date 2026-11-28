package jp.nekofuwa.quest;

enum Task {
    WHEAT("wheat", "実った小麦を収穫", "WHEAT"),
    FISH("fish", "魚を釣る", "FISHING_ROD"),
    MONSTERS("monsters", "モンスターを倒す", "IRON_SWORD"),
    SHEEP("sheep", "羊の毛を刈る", "SHEARS");

    final String id, title, icon;

    Task(String id, String title, String icon) {
        this.id = id;
        this.title = title;
        this.icon = icon;
    }
}
