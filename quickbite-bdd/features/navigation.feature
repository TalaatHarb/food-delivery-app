Feature: Application navigation
  Customers can reach the home page and recover from an unknown address.

  Scenario: Visit the home page
    Given I open the QuickBite home page
    Then I see the QuickBite welcome page
    And the Home navigation link is current

  Scenario: Return home from an unknown address
    When I open an unknown page
    Then I see the page-not-found message
    When I return home using the navigation
    Then I see the QuickBite welcome page

  Scenario: Start ordering from the home page
    Given I open the QuickBite home page
    When I choose to browse restaurants from the home page
    Then I see the restaurant catalog page
