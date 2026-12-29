package com.zacmods.skitterfall.fabric.game;

import com.zacmods.skitterfall.fabric.block.CellMaterial;

/**
 * What everything on the board is made of. To change a theme, swap the materials below; to add one,
 * add an entry here. New looks go in {@link CellMaterial}. An obstacle has three looks, so you can
 * see from a distance how many hits it has left: fresh, chipped and nearly gone.
 */
public enum BlockTheme {
	//         head                          body, alternating                                      obstacle: fresh, chipped, nearly gone                                                      ship
	BUILDER("Builder", CellMaterial.HONEYCOMB_BLOCK, CellMaterial.PURPUR_BLOCK, CellMaterial.PRISMARINE_BRICKS,
			CellMaterial.COBBLED_DEEPSLATE, CellMaterial.BRICKS, CellMaterial.OAK_PLANKS, CellMaterial.QUARTZ_BLOCK),
	CONCRETE("Concrete", CellMaterial.ORANGE_CONCRETE, CellMaterial.MAGENTA_CONCRETE, CellMaterial.CYAN_CONCRETE,
			CellMaterial.LIME_CONCRETE, CellMaterial.YELLOW_CONCRETE, CellMaterial.RED_CONCRETE, CellMaterial.LIGHT_BLUE_CONCRETE),
	WOOL("Wool", CellMaterial.RED_WOOL, CellMaterial.PINK_WOOL, CellMaterial.PURPLE_WOOL,
			CellMaterial.GREEN_WOOL, CellMaterial.YELLOW_WOOL, CellMaterial.GRAY_WOOL, CellMaterial.WHITE_WOOL),
	TERRACOTTA("Terracotta", CellMaterial.YELLOW_TERRACOTTA, CellMaterial.RED_TERRACOTTA, CellMaterial.ORANGE_TERRACOTTA,
			CellMaterial.CYAN_TERRACOTTA, CellMaterial.LIGHT_BLUE_TERRACOTTA, CellMaterial.WHITE_TERRACOTTA, CellMaterial.LIME_TERRACOTTA),
	ORES("Ore blocks", CellMaterial.GOLD_BLOCK, CellMaterial.EMERALD_BLOCK, CellMaterial.DIAMOND_BLOCK,
			CellMaterial.REDSTONE_BLOCK, CellMaterial.COPPER_BLOCK, CellMaterial.COAL_BLOCK, CellMaterial.IRON_BLOCK);

	private final String label;
	private final CellMaterial head;
	private final CellMaterial bodyA;
	private final CellMaterial bodyB;
	/** By hits left, 1 first. */
	private final CellMaterial[] obstacle;
	private final CellMaterial ship;

	BlockTheme(String label, CellMaterial head, CellMaterial bodyA, CellMaterial bodyB, CellMaterial fresh,
			CellMaterial chipped, CellMaterial nearlyGone, CellMaterial ship) {
		this.label = label;
		this.head = head;
		this.bodyA = bodyA;
		this.bodyB = bodyB;
		this.obstacle = new CellMaterial[] {nearlyGone, chipped, fresh};
		this.ship = ship;
	}

	public String label() {
		return label;
	}

	/** A segment's material. Its id never changes, so it keeps its color until it becomes a head. */
	public CellMaterial segment(int id, boolean isHead) {
		return isHead ? head : id % 2 == 0 ? bodyA : bodyB;
	}

	public CellMaterial obstacle(int hitsLeft) {
		return obstacle[Math.max(1, Math.min(obstacle.length, hitsLeft)) - 1];
	}

	public CellMaterial ship() {
		return ship;
	}
}
