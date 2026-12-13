Feature: Restaurant details and menu
  Visitors can browse illustrative menus without signing in.

  Scenario: Open a restaurant and browse its sample menu
    Given a sample restaurant and menu are available
    When I open the restaurant from the catalog
    Then I see the sample restaurant details and menu

  Scenario: Retry a failed restaurant details request
    Given the restaurant details request initially fails
    When I open the restaurant details directly
    Then I can retry the restaurant details request

  Scenario: Open a missing restaurant
    Given the requested restaurant does not exist
    When I open the restaurant details directly
    Then I see that the restaurant was not found

  Scenario: View a restaurant without a menu or working logo
    Given a restaurant has no menu and a broken logo
    When I open the restaurant details directly
    Then I see the empty menu and image placeholder

  Scenario: View supplied restaurant and food images
    Given a restaurant has working images
    When I open the restaurant details directly
    Then I see the supplied restaurant and food images
