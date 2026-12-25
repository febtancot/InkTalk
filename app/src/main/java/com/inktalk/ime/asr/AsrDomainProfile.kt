package com.inktalk.ime.asr

import android.content.Context
import com.inktalk.ime.cli.AgentCli
import com.inktalk.ime.cli.CliHotwordResolver
import com.inktalk.ime.cli.CliVoiceIntent
import com.inktalk.ime.settings.Prefs

sealed interface AsrDomainProfile {
    data object General : AsrDomainProfile

    data class Cli(
        val agent: AgentCli,
        val intent: CliVoiceIntent,
        val draftPrefix: String,
    ) : AsrDomainProfile
}

data class AsrRequestOptions(
    val hotwords: List<String>,
    val enablePunctuation: Boolean,
    val enableInverseTextNormalization: Boolean,
    val enableDisfluencyDetection: Boolean,
)

data class AsrFeatureOptions(
    val enablePunctuation: Boolean,
    val enableInverseTextNormalization: Boolean,
    val enableDisfluencyDetection: Boolean,
)

object AsrDomainProfileResolver {
    fun resolve(context: Context, profile: AsrDomainProfile): AsrRequestOptions {
        val features = featureOptions(
            profile = profile,
            generalPunctuation = Prefs.getBool(context, Prefs.KEY_ENABLE_PUNC, true),
            generalItn = Prefs.getBool(context, Prefs.KEY_ENABLE_ITN, true),
            generalDdc = Prefs.getBool(context, Prefs.KEY_ENABLE_DDC, false),
            cliCommandItn = Prefs.getBool(context, Prefs.KEY_CLI_ENABLE_ITN, true),
        )
        return when (profile) {
            AsrDomainProfile.General -> AsrRequestOptions(
                hotwords = Prefs.requestHotwords(context),
                enablePunctuation = features.enablePunctuation,
                enableInverseTextNormalization = features.enableInverseTextNormalization,
                enableDisfluencyDetection = features.enableDisfluencyDetection,
            )
            is AsrDomainProfile.Cli -> {
                AsrRequestOptions(
                    hotwords = CliHotwordResolver.resolve(
                        selectedAgent = profile.agent,
                        draftPrefix = profile.draftPrefix,
                        enabledAgents = Prefs.enabledCliAgents(context),
                        customRaw = Prefs.cliCustomHotwords(context),
                        priorityRaw = Prefs.cliPriorityHotwords(context),
                    ),
                    enablePunctuation = features.enablePunctuation,
                    enableInverseTextNormalization = features.enableInverseTextNormalization,
                    enableDisfluencyDetection = features.enableDisfluencyDetection,
                )
            }
        }
    }

    fun featureOptions(
        profile: AsrDomainProfile,
        generalPunctuation: Boolean,
        generalItn: Boolean,
        generalDdc: Boolean,
        cliCommandItn: Boolean,
    ): AsrFeatureOptions {
        val commandIntent = profile is AsrDomainProfile.Cli &&
            profile.intent == CliVoiceIntent.COMMAND
        return AsrFeatureOptions(
            enablePunctuation = if (commandIntent) false else generalPunctuation,
            enableInverseTextNormalization = if (commandIntent) cliCommandItn else generalItn,
            enableDisfluencyDetection = if (commandIntent) false else generalDdc,
        )
    }
}
