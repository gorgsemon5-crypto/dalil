package com.youssefhossam.dalil

import android.content.Context

/**
 * The mark on screen is the Dalil Orb. This historic name is kept as a thin subclass so every
 * existing caller (hero, setup header) keeps compiling unchanged, while [DalilOrbView] owns all
 * of the drawing and the seven real voice states.
 */
class RingMarkView(context: Context) : DalilOrbView(context)
