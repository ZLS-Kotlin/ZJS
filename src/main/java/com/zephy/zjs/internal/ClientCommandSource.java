package com.zephy.zjs.internal;

//#if MC<26.4
//$$import net.minecraft.commands.SharedSuggestionProvider;
//#else
import net.minecraft.commands.suggestions.SuggestionContext;
//#endif

import java.util.HashMap;

//#if MC<26.4
//$$public interface ClientCommandSource extends SharedSuggestionProvider {
//#else
public interface ClientCommandSource extends SuggestionContext {
//#endif
    void setContextValue(String key, Object value);

    HashMap<String, Object> getContextValues();
}
