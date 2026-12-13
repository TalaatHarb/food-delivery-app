Feature: Development component reference
  Developers can inspect and use examples at the direct development URL.

  Scenario: Use the responsive form controls
    Given I open the component reference page
    Then the example form fields fit the screen
    When I choose the first example option
    Then the selected option is displayed

  Scenario: Identify component instances without collisions
    Given I open the component reference page
    Then component identifiers are unique
    And the example form fields have their configured identifiers
