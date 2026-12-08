# Nikoautomation V5.3 Repair

Correctif ciblé du blocage `Prompt decoding failed` sur Galaxy S20 FE 5G (Android 13). La cause exacte du retour de llama_decode sur ce téléphone est encore inconnue. Les deux modèles Qwen sont importables d'après les captures, mais la génération sur ARM64 n'a pas été démontrée.

## Modifications
- Lots explicites : positions, séquence, logits ; codes de retour llama_decode affichés, erreurs/avertissements natifs dans Logcat (NikoLLM).
- Chargement, contexte, tokenisation, préfill et génération affichés séparément. Test moteur court de 32 tokens, indépendant du HTML. Contexte 2048, lots 64, deux threads CPU maximum, buffers supplémentaires et offload d'opérations désactivés.
- Import via ACTION_OPEN_DOCUMENT ou ACTION_GET_CONTENT (alternative), demande d'autorisation de lecture ciblée, tentative de persistance si offerte, messages de refus explicites. Le fournisseur Samsung peut encore refuser l'accès ; déplacer le GGUF dans Documents peut aider. Aucune permission Internet ou accès global aux fichiers. Empreintes SHA-256 officielles conservées.
- Identifiant `fr.studioniko.automation.local.repair` séparé pour éviter un conflit de signature avec la V5 existante. Les données privées de V5 restent intactes mais ne sont pas partagées. Réimporter les fichiers originaux déjà téléchargés, sans les retélécharger. Conserver V5. Signature permanente possible avec secrets de dépôt, non configurée ici.

## Validation
Tests Python, Java, C++ de compteurs et messages, syntaxe JS et test navigateur à pont simulé. La CI de la branche `android-v5-repair` doit compiler les ABI arm64-v8a et x86_64, vérifier l'absence de permission Internet, démarrer Android, importer le GGUF 0.5B officiel via un véritable URI MediaStore et le ContentResolver de l'application, puis traiter le prompt de calculatrice en plusieurs lots et générer des tokens sur émulateur x86_64. Ce test n'exerce ni le sélecteur Samsung physique ni la qualité fonctionnelle d'une calculatrice complète. Le test ARM64 physique est encore requis. Aucun moteur externe ajouté. Aucun Vercel, API payante ou abonnement.

Les poids restent séparés : Qwen2.5-Coder-Instruct Q4_K_M 0.5B ou 1.5B, fichiers officiels et hashes du catalogue. llama.cpp MIT, révision a7a98e0fffed794396b3fbad4dcdbbc184963645 ; licence incluse. Le code généré est prévisualisé dans une WebView séparée et reste non vérifié.
