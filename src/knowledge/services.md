# Services du parking

## Assistant intelligent
L'assistant (LLMManagerAgent) comprend les demandes écrites en français, par exemple « je veux une place électrique près de la sortie pour deux heures ». Il en déduit les préférences (type de place, critère, durée), estime le prix et demande la réservation au gestionnaire.

## Réservation avec préférences
On peut demander une place proche de l'entrée, proche de la sortie ou la moins chère, et choisir le type de place : standard, PMR, électrique ou couverte. Le gestionnaire lance alors un appel d'offres (Contract Net) et la place la plus adaptée gagne.

## Recharge électrique
Les places P5 et P10 ont une borne de recharge de 22 kW. La recharge est incluse dans le tarif des places électriques.

## Places couvertes
Les places P4, P7 et P8 sont couvertes par un toit : elles protègent du soleil et de la pluie.

## Accessibilité
Les places PMR P1 et P6 sont les plus proches de l'entrée et sont plus larges.

## Guidage par chemin
Après la réservation, le système calcule le plus court chemin de l'entrée jusqu'à la place avec l'algorithme A*, en évitant les piliers et la zone de travaux. Le chemin est affiché sur le plan et suivi par la voiture dans la vue 3D.

## Interfaces
Le tableau de bord Java Swing, la vue 3D dans le navigateur (http://localhost:8080) et l'architecture dynamique (http://localhost:8080/architecture.html) montrent l'état du parking en direct.
