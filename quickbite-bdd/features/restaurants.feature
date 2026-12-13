Feature: Public restaurant discovery
  Visitors can search and browse restaurants without signing in.

  Scenario: Search and browse pages of restaurants
    Given the restaurant catalog is available
    When I open the restaurants page
    Then I see the first page of restaurants
    When I go to the next restaurant page
    Then I see the second page of restaurants
    When I search for "Italian"
    Then I see matching restaurants on the first page
    When I search for "missing"
    Then I see that no restaurants match

  Scenario: Retry a failed restaurant request
    Given the restaurant catalog initially fails
    When I open the restaurants page
    Then I see a restaurant loading error
    When I retry loading restaurants
    Then I see the first page of restaurants

  Scenario: Browse long restaurant details with a keyboard
    Given the restaurant catalog contains long details
    When I open the restaurants page
    Then the restaurant cards fit the viewport
    When I search using the keyboard
    Then I see that no restaurants match
