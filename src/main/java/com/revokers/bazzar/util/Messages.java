package com.revokers.bazzar.util;

import com.revokers.bazzar.shop.util.Format;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final String PREFIX =
            "<bold><gradient:#6ee7ff:#a78bfa:#f472b6>\u2727 Bazzar</gradient></bold> <dark_gray>\u00bb</dark_gray>";

    private Messages() {
    }

    public static Component buySuccess(int amount, String item, double cost, double balance) {
        return MM.deserialize(PREFIX + " <gray>You bought</gray> <yellow>" + amount + "x " + item
                + "</yellow> <gray>for</gray> <gold>$" + price(cost) + "</gold>"
                + " <dark_gray>\u2502</dark_gray> <gray>balance:</gray> <green>$" + price(balance) + "</green>");
    }

    public static Component notEnoughBalance(double balance, double cost) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Not enough balance</gray>"
                + " <gray>(you have</gray> <green>$" + price(balance) + "</green><gray>).</gray>"
                + " <gray>Need</gray> <gold>$" + price(cost) + "</gold><gray>.</gray>");
    }

    public static Component notEnoughSpace() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Not enough inventory space.</gray>");
    }

    public static Component sellSuccess(int amount, String item, double gain, double balance) {
        return MM.deserialize(PREFIX + " <gray>You sold</gray> <yellow>" + amount + "x " + item
                + "</yellow> <gray>for</gray> <gold>$" + price(gain) + "</gold>"
                + " <dark_gray>\u2502</dark_gray> <gray>balance:</gray> <green>$" + price(balance) + "</green>");
    }

    public static Component noneToSell(String item) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>You don't have any</gray> <yellow>"
                + item + "</yellow><gray>.</gray>");
    }

    public static Component tooManyAtOnce() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Too many items at once.</gray>");
    }

    public static Component balance(double balance) {
        return MM.deserialize(PREFIX + " <gray>Your balance:</gray> <green>$" + price(balance) + "</green>");
    }

    public static Component error(String text) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>" + escape(text) + "</gray>");
    }

    public static Component info(String text) {
        return MM.deserialize(PREFIX + " <aqua>\u25B8</aqua> <gray>" + escape(text) + "</gray>");
    }

    public static Component ahListingPlaced(int amount, String material, double value) {
        return MM.deserialize(PREFIX + " <gray>Listing placed:</gray> <yellow>" + amount + "x " + material
                + "</yellow> <gray>for</gray> <gold>$" + price(value) + "</gold>");
    }

    public static Component ahBackendUnreachable() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Auction backend unreachable.</gray>");
    }

    public static Component ahBackendUnreachable(String detail) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Auction backend unreachable:</gray> <yellow>"
                + escape(detail) + "</yellow>");
    }

    public static Component ahRejected() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>The backend rejected your listing.</gray>");
    }

    public static Component ahNeedItem() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>You must hold an item to sell.</gray>");
    }

    public static Component ahRetrieved(int amount, String material) {
        return MM.deserialize(PREFIX + " <gray>You retrieved</gray> <yellow>" + amount + "x " + material
                + "</yellow> <gray>from the auction house.</gray>");
    }

    public static Component backendUnreachable() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Backend unreachable.</gray>");
    }

    public static Component backendUnreachable(String detail) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Backend unreachable:</gray> <yellow>"
                + escape(detail) + "</yellow>");
    }

    public static Component ahOwnItem() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>You cannot buy your own listing.</gray>");
    }

    public static Component ahRetrieveHint() {
        return MM.deserialize(PREFIX + " <aqua>\u25B8</aqua> <gray>Right-click a listing to retrieve it.</gray>");
    }

    public static Component protectorBlocked(String origin) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Blocked:</gray> <yellow>" + escape(origin)
                + "</yellow> <gray>items cannot enter the economy.</gray>");
    }

    public static Component protectorBlockedStack(String origin, int blockedAmount) {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Blocked:</gray> <yellow>" + blockedAmount + "x " + escape(origin)
                + "</yellow> <gray>items are tainted and cannot be sold.</gray> <dark_gray>(clean items still tradable)</dark_gray>");
    }

    public static Component authRequired(String websiteLink) {
        String link = websiteLink == null ? "website" : websiteLink;
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Enter your password to continue:</gray> <yellow>/bazzar login</yellow>"
                + " <dark_gray>or</dark_gray> <yellow>/bazzar register</yellow>"
                + " <gray>— if you forgot your password please contact our website support</gray> <aqua><click:open_url:'" + escape(link) + "'>" + escape(link) + "</click></aqua>");
    }

    public static Component authNeedLogin() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>You must log in first. Use</gray> <yellow>/bazzar login</yellow>");
    }

    public static Component authSuccess() {
        return MM.deserialize(PREFIX + " <green>\u2714</green> <gray>Authenticated! You can now use</gray> <yellow>/shop</yellow> <gray>&</gray> <yellow>/ah</yellow><gray>.</gray>");
    }

    public static Component authRegistered() {
        return MM.deserialize(PREFIX + " <green>\u2714</green> <gray>Registered and logged in!</gray>");
    }

    public static Component authAlreadyRegistered() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>You are already registered. Use</gray> <yellow>/bazzar login</yellow>");
    }

    public static Component authNotRegistered() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Not registered. Use</gray> <yellow>/bazzar register</yellow>");
    }

    public static Component authWrongPassword() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Wrong password.</gray>");
    }

    public static Component cooldown() {
        return MM.deserialize(PREFIX + " <red>\u2716</red> <gray>Please wait a moment before trying again.</gray>");
    }

    public static Component authGuiTitle() {
        return MM.deserialize(PREFIX + " <gray>Authentication required</gray>");
    }

    private static String price(double value) {
        return Format.price(value);
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
