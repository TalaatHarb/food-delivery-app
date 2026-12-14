Feature: Local sample catalog
  The local stack serves sample restaurants and their stored images.

  Scenario: Browse a sample restaurant with images
    When I search the local catalog for "Jo Sushi"
    And I open the local sample restaurant
    Then I see its sample menu and stored images
