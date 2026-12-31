package com.sgsreplica.core.sgs.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 牌堆：列表末尾为堆顶，摸牌从末尾取（O(1)）。
 *
 * <p>洗牌使用显式 Random 实例，保证同种子可复现。
 */
public final class Deck {
    private final List<Card> cards;

    public Deck(Collection<Card> initialCards) {
        this.cards = new ArrayList<>(initialCards);
    }

    /** 精确移除指定 uid 的牌（不移入弃牌堆，供天劫/鹍浴等从牌堆抽取指定牌使用）。 */
    public boolean removeCard(Card card) {
        return card != null && cards.removeIf(c -> c.getUid() == card.getUid());
    }

    public void shuffle(Random random) {
        Collections.shuffle(cards, random);
    }

    public boolean isEmpty() {
        return cards.isEmpty();
    }

    public int size() {
        return cards.size();
    }

    /** 查看堆顶牌但不移除。 */
    public Card peekTop() {
        if (cards.isEmpty()) {
            throw new IllegalStateException("牌堆为空，无法查看堆顶");
        }
        return cards.get(cards.size() - 1);
    }

    public List<Card> draw(int count) {
        if (count < 0 || count > cards.size()) {
            throw new IllegalArgumentException("摸牌数量非法: " + count + ", 当前牌堆: " + cards.size());
        }
        List<Card> drawn = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            drawn.add(cards.remove(cards.size() - 1));
        }
        return drawn;
    }

    public void addBottom(Card card) {
        cards.add(0, card);
    }

    /** 把一张牌精确放到牌堆顶（末尾）。 */
    public void addTop(Card card) {
        cards.add(card);
    }

    /** 从牌堆底摸 1 张（寸目等效果专用，不影响判定翻牌）。 */
    public Card drawBottom() {
        if (cards.isEmpty()) {
            throw new IllegalStateException("牌堆为空，无法从底摸牌");
        }
        return cards.remove(0);
    }

    /** 从牌堆底连续摸 count 张（顺序为底向上）。 */
    public List<Card> drawBottom(int count) {
        if (count < 0 || count > cards.size()) {
            throw new IllegalArgumentException("底摸数量非法: " + count + ", 当前牌堆: " + cards.size());
        }
        List<Card> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(cards.remove(0));
        }
        return out;
    }

    public void addBottomAll(Collection<Card> toAdd) {
        List<Card> copy = new ArrayList<>(toAdd);
        for (int i = copy.size() - 1; i >= 0; i--) {
            cards.add(0, copy.get(i));
        }
    }

    public List<Card> snapshot() {
        return Collections.unmodifiableList(new ArrayList<>(cards));
    }

    /** 查看堆顶 count 张（顶牌在前，不修改牌堆顺序）。 */
    public List<Card> peekTopCards(int count) {
        List<Card> out = new ArrayList<>();
        int n = Math.min(Math.max(0, count), cards.size());
        for (int i = 0; i < n; i++) {
            out.add(cards.get(cards.size() - 1 - i));
        }
        return out;
    }

    /**
     * 原子重排已从堆顶取出的牌：topOrder 顶牌在前依次放回堆顶，bottomOrder 其余牌按给定顺序放回牌堆底。
     * 不触碰任何 Random 与种子状态。
     */
    public void reorderTop(List<Card> topOrder, List<Card> bottomOrder) {
        List<Card> top = topOrder == null ? List.of() : topOrder;
        List<Card> bottom = bottomOrder == null ? List.of() : bottomOrder;
        for (Card c : top) {
            removeByUid(c.getUid());
        }
        for (Card c : bottom) {
            removeByUid(c.getUid());
        }
        for (int i = bottom.size() - 1; i >= 0; i--) {
            cards.add(0, bottom.get(i));
        }
        for (int i = top.size() - 1; i >= 0; i--) {
            cards.add(top.get(i));
        }
    }

    private void removeByUid(int uid) {
        cards.removeIf(c -> c.getUid() == uid);
    }

    /** 把指定牌（须已在牌堆中）按给定顺序移到堆顶（顶牌在前），其余牌相对顺序保持不变。 */
    public void moveToTopOrder(List<Card> orderedTop) {
        if (orderedTop == null || orderedTop.isEmpty()) {
            return;
        }
        for (Card c : orderedTop) {
            removeByUid(c.getUid());
        }
        for (int i = orderedTop.size() - 1; i >= 0; i--) {
            cards.add(orderedTop.get(i));
        }
    }
}
