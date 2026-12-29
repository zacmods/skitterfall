package com.zacmods.skitterfall.fabric.game;

/** How the player moves the ship. */
public enum Steering {
	/** The ship slides to the column under the crosshair. */
	LOOK("Look left and right"),
	/** The left and right arrow keys, so the player can look around freely. */
	KEYS("Arrow keys");

	private final String label;

	Steering(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
