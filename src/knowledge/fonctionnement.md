# Fonctionnement du système

## Les agents
Le système est un système multi-agent JADE. CarAgent représente une voiture. ParkingSpotAgent représente une place (10 places). ParkingManagerAgent gère réellement les places et les réservations. PaymentAgent calcule le prix. LLMManagerAgent est l'assistant intelligent qui comprend les demandes et raisonne sur les préférences.

## Attribution d'une place
Le gestionnaire envoie un appel d'offres (CFP) à toutes les places avec les préférences du conducteur. Chaque place libre propose un coût (PROPOSE) calculé avec la longueur du chemin A* et sa compatibilité avec les préférences. Les places occupées refusent (REFUSE). Le gestionnaire accepte l'offre la moins chère (ACCEPT_PROPOSAL) et rejette les autres.

## Parking complet
Si aucune place ne propose, le gestionnaire répond que le parking est complet et la voiture repart.

## Messages
Tous les agents communiquent par messages FIPA-ACL : REQUEST, INFORM, CFP, PROPOSE, ACCEPT_PROPOSAL, REJECT_PROPOSAL, REFUSE, AGREE, QUERY_REF. Les agents se trouvent grâce aux pages jaunes (DF).
