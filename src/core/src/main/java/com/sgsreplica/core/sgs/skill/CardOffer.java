package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

/** 代打/代理响应提供的一张原牌及其来源角色（如激将由队友提供手牌杀）。 */
public record CardOffer(Card card, Player owner) {
}
