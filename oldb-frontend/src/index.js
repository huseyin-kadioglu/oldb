import React from "react";
import ReactDOM from "react-dom/client";
import { BrowserRouter as Router } from "react-router-dom";

import { LocalizationProvider } from "@mui/x-date-pickers";
import { AdapterDayjs } from "@mui/x-date-pickers/AdapterDayjs";

import { renewSession } from "./utils/authSession";



const App = process.env.REACT_APP_ADMIN_ONLY === "true"
  ? require("./StaffApp").default
  : require("./App").default;

const root = ReactDOM.createRoot(document.getElementById("root"));
renewSession().then(() => root.render(
  <Router>
    <LocalizationProvider dateAdapter={AdapterDayjs}>
      <App />
    </LocalizationProvider>
  </Router>
));
