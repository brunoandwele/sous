package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * A recipe is stored as one JSON document per row: it is always read whole, and a new field needs no schema
 * migration, only a default here.
 */
internal fun Recipe.toJson(): String = JSONObject()
    .put("title", sTitle)
    .put("servings", iServings)
    .put("ingredients", JSONArray(lsIngredients.map { JSONObject().put("name", it.sName).put("amount", it.sAmount) }))
    .put("steps", JSONArray(lsSteps.map { JSONObject().put("text", it.sText).putOpt("minutes", it.iMinutes) }))
    .putOpt("image", sImageUrl)
    .toString()

/** Null when the row is not a recipe this version can read; the book skips it instead of failing the list. */
internal fun recipeOf(sJson: String): Recipe? = try {
    val cRoot = JSONObject(sJson)
    Recipe(
        sTitle = cRoot.getString("title"),
        iServings = cRoot.optInt("servings", 1),
        lsIngredients = cRoot.optJSONArray("ingredients").objects().map { cItem ->
            Ingredient(sName = cItem.getString("name"), sAmount = cItem.text("amount"))
        },
        lsSteps = cRoot.optJSONArray("steps").objects().map { cItem ->
            RecipeStep(sText = cItem.getString("text"), iMinutes = cItem.optInt("minutes", -1).takeIf { it >= 0 })
        },
        sImageUrl = cRoot.text("image").takeIf { it.isNotEmpty() },
    )
} catch (eBroken: JSONException) {
    null
}

/** "Feijoada à Mineira" and "feijoada a mineira" are the same recipe. */
internal fun titleKey(sTitle: String): String = Normalizer.normalize(sTitle.trim(), Normalizer.Form.NFD)
    .replace(COMBINING_MARKS, "")
    .lowercase(Locale.ROOT)
    .replace(SPACES, " ")

/** On Android, optString turns a JSON null into the word "null". */
private fun JSONObject.text(sKey: String): String = if (isNull(sKey)) "" else optString(sKey)

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")
