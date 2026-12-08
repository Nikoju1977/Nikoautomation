#pragma once
#include <string>
inline std::string decode_status(int code,int pos,int count,bool cancelled,bool timed_out) {
    const char * reason = code==1 ? "cache KV sans emplacement" :
        code==2 ? (cancelled ? "annulation demandee" : timed_out ? "delai depasse" : "calcul interrompu") :
        code==-1 ? "lot de tokens invalide" : code<-1 ? "erreur interne du moteur" : "code non reconnu";
    return "llama_decode rc="+std::to_string(code)+" | "+reason+" | position="+std::to_string(pos)+" | lot="+std::to_string(count);
}
